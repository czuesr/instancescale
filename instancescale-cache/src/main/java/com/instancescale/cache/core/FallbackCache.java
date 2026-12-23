package com.instancescale.cache.core;

import com.github.benmanes.caffeine.cache.Cache;
import com.instancescale.cache.sync.CacheInvalidateProducer;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.support.AbstractValueAdaptingCache;
import org.springframework.data.redis.cache.RedisCache;

import jakarta.annotation.Nullable;
import java.util.concurrent.Callable;

/**
 * 带降级能力的双层缓存实现
 *
 * <p>核心组件：同时维护 Redis（远程共享缓存）和 Caffeine（本地缓存）两层存储，
 * 通过 RedisHealthChecker 动态判断当前应使用哪一层缓存。</p>
 *
 * <p>读写策略：</p>
 * <ul>
 *   <li><b>读取（lookup/get）</b>：先 L1 Caffeine；未命中再读 Redis 并回填 L1；Redis 异常降级 L1</li>
 *   <li><b>写入（put/putIfAbsent）</b>：同时写入 Caffeine 和 Redis（Redis 失败仅降级不阻塞）</li>
 *   <li><b>删除（evict）</b>：同时删除 Caffeine 和 Redis，Redis 失败时通过 MQ 广播通知</li>
 *   <li><b>清空（clear）</b>：同时清空 Caffeine 和 Redis，Redis 失败时通过 MQ 广播通知</li>
 * </ul>
 *
 * <p>降级机制：当 Redis 操作抛出异常时，自动标记 Redis 为不健康状态，
 * 后续操作将直接使用 Caffeine 本地缓存。</p>
 *
 * <p>MQ 广播：当 Redis 不可用时，通过 CacheInvalidateProducer 发送失效消息，
 * 通知其他实例清除本地缓存，保证最终一致性。</p>
 */
@Slf4j
public class FallbackCache extends AbstractValueAdaptingCache {

    /** 缓存名称 */
    private final String name;

    /** Redis 缓存实例（可能为 null，表示 Redis 不可用） */
    private final RedisCache redisCache;

    /** Caffeine 本地缓存实例 */
    private final Cache<Object, Object> caffeineCache;

    /** Redis 健康检查器，用于判断当前是否可以使用 Redis */
    private final RedisHealthChecker redisHealthChecker;

    /** 缓存失效消息生产者（可选），用于多实例间 MQ 广播 */
    @Setter
    @Nullable
    private CacheInvalidateProducer invalidateProducer;

    /**
     * 构造函数
     *
     * @param name              缓存名称
     * @param redisCache        Redis 缓存实例（可为 null）
     * @param caffeineCache     Caffeine 本地缓存实例
     * @param redisHealthChecker Redis 健康检查器
     */
    public FallbackCache(String name, @Nullable RedisCache redisCache,
                         Cache<Object, Object> caffeineCache, RedisHealthChecker redisHealthChecker) {
        // super(true) 表示允许 null 值缓存
        super(true);
        this.name = name;
        this.redisCache = redisCache;
        this.caffeineCache = caffeineCache;
        this.redisHealthChecker = redisHealthChecker;
    }

    /**
     * 获取缓存名称
     *
     * @return 缓存名称
     */
    @Override
    public String getName() {
        return name;
    }

    /**
     * 获取底层原生缓存对象
     *
     * @return 当前 FallbackCache 实例自身
     */
    @Override
    public Object getNativeCache() {
        return this;
    }

    /**
     * 获取 Caffeine 本地缓存实例（用于外部直接操作本地缓存）
     *
     * @return Caffeine Cache 实例
     */
    public Cache<Object, Object> getCaffeineCache() {
        return caffeineCache;
    }

    /**
     * 判断当前是否可以使用 Redis
     *
     * <p>两个条件同时满足：Redis 缓存实例非空 且 Redis 健康状态为 true。</p>
     *
     * @return true 表示可以使用 Redis
     */
    private boolean canUseRedis() {
        return redisCache != null && redisHealthChecker.isRedisHealthy();
    }

    /**
     * 查找缓存值（不触发加载）
     *
     * <p>读取策略：</p>
     * <ol>
     *   <li>先读 Caffeine L1</li>
     *   <li>L1 未命中且 Redis 可用：读 Redis，命中后回填 L1</li>
     *   <li>Redis 异常则 markUnhealthy 并再读 L1</li>
     * </ol>
     *
     * @param key 缓存 key
     * @return 缓存值，不存在返回 null
     */
    @Override
    protected Object lookup(Object key) {
        Object local = caffeineCache.getIfPresent(key);
        if (local != null) {
            return local;
        }
        if (canUseRedis()) {
            try {
                ValueWrapper valueWrapper = redisCache.get(key);
                if (valueWrapper == null) {
                    return null;
                }
                Object value = valueWrapper.get();
                if (value != null) {
                    caffeineCache.put(key, value);
                }
                return value;
            } catch (Exception e) {
                log.warn("Redis lookup failed for key: {}, falling back to caffeine", key, e);
                redisHealthChecker.markUnhealthy();
                return caffeineCache.getIfPresent(key);
            }
        }
        return null;
    }

    /**
     * 获取缓存值，如果不存在则通过 valueLoader 加载
     *
     * <p>与 lookup 不同，此方法支持缓存未命中时自动加载数据。</p>
     *
     * @param key         缓存 key
     * @param valueLoader 缓存未命中时的数据加载器
     * @return 缓存值
     */
    @Override
    @SuppressWarnings("unchecked")
    public <T> T get(Object key, Callable<T> valueLoader) {
        Object local = caffeineCache.getIfPresent(key);
        if (local != null) {
            return (T) local;
        }
        if (canUseRedis()) {
            try {
                T value = redisCache.get(key, valueLoader);
                if (value != null) {
                    caffeineCache.put(key, value);
                }
                return value;
            } catch (Exception e) {
                log.warn("Redis get failed for key: {}, falling back to caffeine", key, e);
                redisHealthChecker.markUnhealthy();
                return getFromCaffeineWithLoader(key, valueLoader);
            }
        }
        return getFromCaffeineWithLoader(key, valueLoader);
    }

    /**
     * 从 Caffeine 缓存中获取值，不存在则通过 valueLoader 加载并缓存
     *
     * <p>使用 Caffeine 的 get(key, mappingFunction) 原子操作，
     * 保证并发场景下只加载一次。</p>
     *
     * @param key         缓存 key
     * @param valueLoader 数据加载器
     * @return 缓存值
     */
    @SuppressWarnings("unchecked")
    private <T> T getFromCaffeineWithLoader(Object key, Callable<T> valueLoader) {
        try {
            return (T) caffeineCache.get(key, k -> {
                try {
                    return valueLoader.call();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
        } catch (ValueRetrievalException e) {
            throw e;
        } catch (Exception e) {
            throw new ValueRetrievalException(key, valueLoader, e);
        }
    }

    /**
     * 写入缓存
     *
     * <p>同时写入 Caffeine 和 Redis 两层缓存。
     * Redis 写入失败时仅降级，不影响 Caffeine 中的数据。</p>
     *
     * @param key   缓存 key
     * @param value 缓存值
     */
    @Override
    public void put(Object key, Object value) {
        // 先写入本地 Caffeine 缓存（toStoreValue 处理 null 值包装）
        caffeineCache.put(key, toStoreValue(value));
        if (canUseRedis()) {
            try {
                // 写入 Redis 共享缓存
                redisCache.put(key, value);
            } catch (Exception e) {
                // Redis 写入失败，标记为不健康，但本地 Caffeine 数据已更新
                redisHealthChecker.markUnhealthy();
                log.warn("Redis put failed for key: {}", key, e);
            }
        }
    }

    /**
     * 仅在缓存不存在时写入（putIfAbsent 语义）
     *
     * <p>与 put 的区别：putIfAbsent 只在 key 不存在时才写入，已存在则返回旧值。</p>
     *
     * @param key   缓存 key
     * @param value 缓存值
     * @return 已存在的值（如果 key 已存在），否则返回 null
     */
    @Override
    @Nullable
    public ValueWrapper putIfAbsent(Object key, @Nullable Object value) {
        // 先检查 Caffeine 中是否已存在
        Object existing = caffeineCache.getIfPresent(key);
        if (existing != null) {
            // Caffeine 中已存在，直接返回旧值包装
            return () -> existing;
        }
        if (canUseRedis()) {
            try {
                // 先问 Redis：L1 未命中不代表共享层没有值
                ValueWrapper redisExisting = redisCache.putIfAbsent(key, value);
                if (redisExisting != null) {
                    Object redisValue = redisExisting.get();
                    if (redisValue != null) {
                        caffeineCache.put(key, redisValue);
                    }
                    return redisExisting;
                }
                caffeineCache.put(key, toStoreValue(value));
                return null;
            } catch (Exception e) {
                redisHealthChecker.markUnhealthy();
                log.warn("Redis 缓存 putIfAbsent 失败: cache={}, key={}", name, key, e);
            }
        }
        // Redis 不可用时仅在 L1 上做 putIfAbsent
        caffeineCache.put(key, toStoreValue(value));
        return null;
    }

    /**
     * 删除缓存
     *
     * <p>同时删除 Caffeine 和 Redis 中的缓存数据。
     * 当 Redis 操作失败时，通过 MQ 广播通知其他实例清除本地缓存。</p>
     *
     * @param key 缓存 key
     */
    @Override
    public void evict(Object key) {
        // 先删除本地 Caffeine 缓存
        caffeineCache.invalidate(key);
        if (canUseRedis()) {
            try {
                // 删除 Redis 缓存
                redisCache.evict(key);
            } catch (Exception e) {
                // Redis 删除失败，标记为不健康，并广播失效消息
                log.warn("Redis evict failed for key: {}", key, e);
                redisHealthChecker.markUnhealthy();
                broadcastEvict(key);
            }
        } else {
            // Redis 不可用，广播失效消息通知其他实例
            broadcastEvict(key);
        }
    }

    /**
     * 清空缓存
     *
     * <p>同时清空 Caffeine 和 Redis 中的所有缓存数据。
     * 当 Redis 操作失败时，通过 MQ 广播通知其他实例清空本地缓存。</p>
     */
    @Override
    public void clear() {
        // 先清空本地 Caffeine 缓存
        caffeineCache.invalidateAll();
        if (canUseRedis()) {
            try {
                // 清空 Redis 缓存
                redisCache.clear();
            } catch (Exception e) {
                // Redis 清空失败，标记为不健康，并广播清空消息
                log.warn("Redis clear failed", e);
                redisHealthChecker.markUnhealthy();
                broadcastClear();
            }
        } else {
            // Redis 不可用，广播清空消息通知其他实例
            broadcastClear();
        }
    }

    /**
     * 广播单个 key 失效消息
     *
     * <p>通过 MQ 通知其他应用实例清除其本地 Caffeine 缓存中的对应 key。</p>
     *
     * @param key 需要失效的缓存 key
     */
    private void broadcastEvict(Object key) {
        if (invalidateProducer != null) {
            try {
                invalidateProducer.sendEvictMessage(name, key);
            } catch (Exception e) {
                log.warn("Failed to broadcast evict message", e);
            }
        }
    }

    /**
     * 广播整个缓存清空消息
     *
     * <p>通过 MQ 通知其他应用实例清空其本地 Caffeine 缓存中的整个缓存区域。</p>
     */
    private void broadcastClear() {
        if (invalidateProducer != null) {
            try {
                invalidateProducer.sendClearMessage(name);
            } catch (Exception e) {
                log.warn("Failed to broadcast clear message", e);
            }
        }
    }

    /**
     * 清除本地 Caffeine 缓存中的单个 key（由 MQ 消费者调用）
     *
     * <p>当收到其他实例发送的缓存失效消息时，仅清除本地 Caffeine 缓存，
     * 不影响 Redis（Redis 是共享存储，由写入方负责）。</p>
     *
     * @param key 需要失效的缓存 key
     */
    public void invalidateLocalCache(Object key) {
        caffeineCache.invalidate(key);
    }

    /**
     * 清空本地 Caffeine 缓存的所有数据（由 MQ 消费者调用）
     *
     * <p>当收到其他实例发送的缓存清空消息时调用。</p>
     */
    public void clearLocalCache() {
        caffeineCache.invalidateAll();
    }

    /**
     * 清空 Redis 缓存（不清本地缓存）
     *
     * <p>仅在 Redis 恢复后的渐进式恢复阶段调用，
     * 用于确保各实例的 Redis 数据一致。</p>
     */
    public void clearRedisCache() {
        if (redisCache != null) {
            redisCache.clear();
            log.info("[Redis恢复] 已清空 Redis 缓存：Cache:{}", name);
        }
    }
}
