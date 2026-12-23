package com.instancescale.cache.core;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.instancescale.cache.sync.CacheInvalidateProducer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.cache.CacheManager;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.lang.Nullable;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/**
 * 带降级能力的缓存管理器
 *
 * <p>核心组件：包装 RedisCacheManager，为每个缓存名称创建 FallbackCache 实例。
 * FallbackCache 内部维护 Redis + Caffeine 双层缓存，当 Redis 不可用时自动降级到 Caffeine。</p>
 *
 * <p>主要职责：</p>
 * <ul>
 *   <li>管理所有 FallbackCache 实例的生命周期（ConcurrentHashMap 缓存）</li>
 *   <li>创建缓存时同时构建 Redis 缓存和 Caffeine 本地缓存</li>
 *   <li>Redis 恢复时执行渐进式恢复策略（先清 Redis，再清 Caffeine）</li>
 *   <li>支持 MQ 消息生产者的动态注入</li>
 * </ul>
 *
 * <p>Redis 恢复策略：</p>
 * <ol>
 *   <li>立即开始批量清空各个 Redis 缓存区域（每个区域之间有间隔，避免突发压力）</li>
 *   <li>延迟 N 秒后清空所有本地 Caffeine 缓存</li>
 * </ol>
 *
 * <p>这样设计的原因：Redis 故障期间各实例的 Caffeine 缓存数据可能不一致，
 * 恢复后需要确保所有实例使用一致的 Redis 数据。</p>
 */
@Slf4j
public class FallbackCacheManager implements CacheManager, DisposableBean {

    /** Redis 缓存管理器，提供 Redis 缓存的底层能力 */
    private final RedisCacheManager redisCacheManager;

    /** Redis 健康检查器，判断当前是否应该使用 Redis */
    private final RedisHealthChecker redisHealthChecker;

    /** Caffeine 本地缓存最大条目数 */
    private final int caffeineMaxSize;

    /** Caffeine 本地缓存写后过期时间 */
    private final Duration caffeineTtl;

    /** Redis 恢复后延迟清除本地缓存的秒数 */
    private final int recoveryLocalCacheDelaySeconds;

    /** Redis 恢复后批量清空 Redis 缓存的间隔毫秒数 */
    private final int recoveryBatchClearIntervalMs;

    /** 调度器，用于 Redis 恢复后的延迟缓存清理任务 */
    private final ScheduledExecutorService scheduler;

    /** 缓存失效消息生产者（可选），用于多实例间 MQ 广播 */
    @Nullable
    private CacheInvalidateProducer invalidateProducer;

    /** 缓存名称 -> FallbackCache 映射，使用 ConcurrentHashMap 保证线程安全 */
    private final ConcurrentMap<String, FallbackCache> cacheMap = new ConcurrentHashMap<>();

    /**
     * 构造函数
     *
     * @param redisCacheManager              Redis 缓存管理器
     * @param redisHealthChecker             Redis 健康检查器
     * @param caffeineMaxSize                Caffeine 最大容量
     * @param caffeineTtl                    Caffeine 过期时间
     * @param recoveryLocalCacheDelaySeconds Redis 恢复后延迟清除本地缓存的秒数
     * @param recoveryBatchClearIntervalMs   Redis 恢复后批量清空的间隔毫秒数
     */
    public FallbackCacheManager(RedisCacheManager redisCacheManager, RedisHealthChecker redisHealthChecker,
                                 int caffeineMaxSize, Duration caffeineTtl,
                                 int recoveryLocalCacheDelaySeconds, int recoveryBatchClearIntervalMs) {
        this.redisCacheManager = redisCacheManager;
        this.redisHealthChecker = redisHealthChecker;
        this.caffeineMaxSize = caffeineMaxSize;
        this.caffeineTtl = caffeineTtl;
        this.recoveryLocalCacheDelaySeconds = recoveryLocalCacheDelaySeconds;
        this.recoveryBatchClearIntervalMs = recoveryBatchClearIntervalMs;

        // 阿里规范：禁止 Executors 工厂方法；显式单线程调度池 + 命名守护线程
        ScheduledThreadPoolExecutor recoveryScheduler = new ScheduledThreadPoolExecutor(1, r -> {
            Thread t = new Thread(r, "cache-recovery-scheduler");
            t.setDaemon(true);
            return t;
        });
        recoveryScheduler.setRemoveOnCancelPolicy(true);
        this.scheduler = recoveryScheduler;

        // 注册 Redis 恢复回调
        redisHealthChecker.setOnRedisRecovered(this::onRedisRecovered);
        log.info("FallbackCacheManager 初始化完成, Caffeine: maxSize={}, ttl={}s", caffeineMaxSize, caffeineTtl.getSeconds());
    }

    /**
     * 动态设置 MQ 消息生产者
     *
     * <p>设置后会同步更新所有已存在的 FallbackCache 实例的生产者引用。</p>
     *
     * @param invalidateProducer MQ 消息生产者（可为 null）
     */
    public void setInvalidateProducer(@Nullable CacheInvalidateProducer invalidateProducer) {
        this.invalidateProducer = invalidateProducer;
        // 同步更新已创建的所有 FallbackCache 实例
        for (FallbackCache cache : cacheMap.values()) {
            cache.setInvalidateProducer(invalidateProducer);
        }
        log.info("已设置 CacheInvalidateProducer, 更新了 {} 个已存在的缓存", cacheMap.size());
    }

    /**
     * Redis 恢复回调
     *
     * <p>当 RedisHealthChecker 检测到 Redis 从故障恢复时触发。
     * 执行渐进式恢复：先清空 Redis 缓存，延迟后再清空本地 Caffeine 缓存。</p>
     */
    private void onRedisRecovered() {
        log.info("[Redis恢复] 开始渐进式恢复, 共 {} 个缓存", cacheMap.size());
        // 第一步：渐进式清空 Redis 缓存（每个区域之间有间隔）
        clearRedisCachesGradually();
        // 第二步：延迟后清空所有本地 Caffeine 缓存
        scheduler.schedule(this::clearAllLocalCachesOnly, recoveryLocalCacheDelaySeconds, TimeUnit.SECONDS);
    }

    /**
     * 渐进式清空 Redis 缓存
     *
     * <p>逐个清空各缓存区域的 Redis 数据，每个区域之间有间隔（默认 100ms），
     * 避免同时清空所有缓存造成 Redis 突发压力。</p>
     */
    private void clearRedisCachesGradually() {
        List<FallbackCache> caches = new ArrayList<>(cacheMap.values());
        for (int i = 0; i < caches.size(); i++) {
            FallbackCache cache = caches.get(i);
            try {
                cache.clearRedisCache();
                // 除最后一个缓存外，每个清空操作之间插入间隔
                if (i < caches.size() - 1 && recoveryBatchClearIntervalMs > 0) {
                    Thread.sleep(recoveryBatchClearIntervalMs);
                }
            } catch (InterruptedException e) {
                // 保持中断标志，退出循环
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.warn("[Redis恢复] 清空 Redis 缓存失败: cache={}", cache.getName());
            }
        }
    }

    /**
     * 清空所有本地 Caffeine 缓存（不清 Redis）
     *
     * <p>在 Redis 恢复后的延迟阶段调用，确保各实例本地缓存数据一致。</p>
     */
    private void clearAllLocalCachesOnly() {
        log.info("[Redis恢复] 开始清空本地缓存, 共 {} 个", cacheMap.size());
        for (FallbackCache cache : cacheMap.values()) {
            cache.clearLocalCache();
        }
    }

    /**
     * 获取指定名称的缓存实例
     *
     * <p>使用 computeIfAbsent 保证每个缓存名称只创建一次 FallbackCache。
     * 首次获取时会同时创建 Caffeine 本地缓存和 Redis 缓存。</p>
     *
     * @param name 缓存名称
     * @return FallbackCache 实例（实现了 Spring Cache 接口）
     */
    @Override
    public org.springframework.cache.Cache getCache(String name) {
        return cacheMap.computeIfAbsent(name, this::createFallbackCache);
    }

    /**
     * 创建 FallbackCache 实例
     *
     * <p>创建流程：</p>
     * <ol>
     *   <li>构建 Caffeine 本地缓存</li>
     *   <li>尝试获取 Redis 缓存（可能因 Redis 不可用而失败）</li>
     *   <li>组装 FallbackCache（Redis + Caffeine 双层）</li>
     * </ol>
     *
     * @param name 缓存名称
     * @return 新创建的 FallbackCache 实例
     */
    private FallbackCache createFallbackCache(String name) {
        // 构建 Caffeine 本地缓存
        Cache<Object, Object> caffeineCache = buildCaffeineCache();
        RedisCache redisCache = null;
        try {
            // 尝试从 RedisCacheManager 获取 Redis 缓存
            org.springframework.cache.Cache cache = redisCacheManager.getCache(name);
            if (cache != null) {
                // 解包 RedisCache，去除 TransactionAwareCacheDecorator 等包装层
                redisCache = unwrapRedisCache(cache);
            }
        } catch (Exception e) {
            // Redis 获取失败，标记为不健康，触发降级
            log.warn("获取 Redis 缓存 {} 失败: {}", name, e.getMessage());
            redisHealthChecker.markUnhealthy();
        }
        // 创建双层缓存
        FallbackCache fallbackCache = new FallbackCache(name, redisCache, caffeineCache, redisHealthChecker);
        fallbackCache.setInvalidateProducer(invalidateProducer);
        log.info("创建降级缓存: {}, Redis可用: {}", name, redisCache != null);
        return fallbackCache;
    }

    /**
     * 从 Spring Cache 实例中解包出原生 RedisCache
     *
     * <p>Spring 可能会用 TransactionAwareCacheDecorator 等装饰器包装 Cache，
     * 此方法递归解包获取底层的 RedisCache 实例。</p>
     *
     * @param cache Spring Cache 实例
     * @return 原生 RedisCache，如果无法解包则返回 null
     */
    @Nullable
    private RedisCache unwrapRedisCache(org.springframework.cache.Cache cache) {
        if (cache instanceof RedisCache) {
            return (RedisCache) cache;
        }
        // 递归解包 TransactionAwareCacheDecorator
        if (cache instanceof TransactionAwareCacheDecorator) {
            return unwrapRedisCache(((TransactionAwareCacheDecorator) cache).getTargetCache());
        }
        return null;
    }

    /**
     * 构建 Caffeine 本地缓存实例
     *
     * <p>配置说明：</p>
     * <ul>
     *   <li>maximumSize - 最大缓存条目数，超出后按 LRU 策略淘汰</li>
     *   <li>expireAfterWrite - 写后过期时间，防止本地缓存长期持有过期数据</li>
     *   <li>recordStats - 开启缓存统计（命中率等指标）</li>
     * </ul>
     *
     * @return Caffeine Cache 实例
     */
    private Cache<Object, Object> buildCaffeineCache() {
        return Caffeine.newBuilder()
                .maximumSize(caffeineMaxSize)    // 最大条目数
                .expireAfterWrite(caffeineTtl)   // 写后过期
                .recordStats()                   // 开启统计
                .build();
    }

    /**
     * 获取所有已注册的缓存名称集合
     *
     * <p>合并本地缓存映射和 RedisCacheManager 中的缓存名称。</p>
     *
     * @return 缓存名称集合
     */
    @Override
    public Collection<String> getCacheNames() {
        Set<String> names = new HashSet<>(cacheMap.keySet());
        try {
            names.addAll(redisCacheManager.getCacheNames());
        } catch (Exception e) {
            log.warn("获取 Redis 缓存名称列表失败: {}", e.getMessage());
        }
        return names;
    }

    /**
     * 容器销毁时关闭恢复调度线程，避免守护线程泄漏到下一轮测试或热部署。
     */
    @Override
    public void destroy() {
        scheduler.shutdownNow();
    }
}
