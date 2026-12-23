package com.instancescale.cache.core;

import com.instancescale.cache.core.FallbackCacheManager;
import com.instancescale.cache.core.RedisHealthChecker;
import com.instancescale.cache.sync.CacheInvalidateProducer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;

import java.time.Duration;
import java.util.Map;

/**
 * FallbackCacheManager 构建器
 *
 * <p>采用 Builder 模式构建 FallbackCacheManager 实例，封装了 Redis 缓存管理器和
 * Caffeine 本地缓存的配置细节，提供链式 API 便于灵活配置。</p>
 *
 * <p>配置项说明：</p>
 * <ul>
 *   <li><b>cacheConfigurations</b> - 各缓存名称对应的 Redis 缓存配置（TTL、序列化等）</li>
 *   <li><b>defaultConfiguration</b> - Redis 缓存默认配置</li>
 *   <li><b>caffeineMaxSize</b> - Caffeine 本地缓存最大容量，默认 10000</li>
 *   <li><b>caffeineTtl</b> - Caffeine 本地缓存过期时间，默认 10 分钟</li>
 *   <li><b>transactionAware</b> - 是否开启事务感知，开启后缓存操作与 Spring 事务同步</li>
 *   <li><b>recoveryLocalCacheDelaySeconds</b> - Redis 恢复后延迟清除本地缓存的秒数</li>
 *   <li><b>recoveryBatchClearIntervalMs</b> - Redis 恢复后批量清空 Redis 缓存的间隔（毫秒）</li>
 *   <li><b>invalidateProducer</b> - 缓存失效消息生产者（用于 MQ 广播）</li>
 * </ul>
 */
@Slf4j
public class FallbackCacheManagerBuilder {

    /** Redis 连接工厂，用于创建 RedisCacheWriter */
    private final RedisConnectionFactory connectionFactory;

    /** Redis 健康检查器，传递给 FallbackCacheManager 用于状态判断 */
    private final RedisHealthChecker healthChecker;

    /** 各缓存名称的 Redis 缓存配置映射 */
    private Map<String, RedisCacheConfiguration> cacheConfigurations;

    /** Redis 缓存默认配置 */
    private RedisCacheConfiguration defaultConfiguration;

    /** Caffeine 本地缓存最大条目数 */
    private int caffeineMaxSize = 10000;

    /** Caffeine 本地缓存写后过期时间，默认 10 分钟 */
    private Duration caffeineTtl = Duration.ofMinutes(10);

    /** 是否启用事务感知（与 Spring 事务同步缓存操作） */
    private boolean transactionAware = true;

    /** Redis 恢复后，延迟清除本地缓存的秒数（默认 30 秒） */
    private int recoveryLocalCacheDelaySeconds = 30;

    /** Redis 恢复后，批量清空各缓存区域的间隔毫秒数（默认 100ms） */
    private int recoveryBatchClearIntervalMs = 100;

    /** 缓存失效消息生产者（可选，用于多实例间 MQ 广播） */
    private CacheInvalidateProducer invalidateProducer;

    /**
     * 私有构造函数，通过静态工厂方法创建
     *
     * @param connectionFactory Redis 连接工厂
     * @param healthChecker     Redis 健康检查器
     */
    private FallbackCacheManagerBuilder(RedisConnectionFactory connectionFactory, RedisHealthChecker healthChecker) {
        this.connectionFactory = connectionFactory;
        this.healthChecker = healthChecker;
    }

    /**
     * 创建构建器实例
     *
     * @param connectionFactory Redis 连接工厂
     * @param healthChecker     Redis 健康检查器
     * @return 新的构建器实例
     */
    public static FallbackCacheManagerBuilder builder(RedisConnectionFactory connectionFactory, RedisHealthChecker healthChecker) {
        return new FallbackCacheManagerBuilder(connectionFactory, healthChecker);
    }

    /**
     * 设置各缓存名称的 Redis 缓存配置
     *
     * @param cacheConfigurations 缓存名称 -> RedisCacheConfiguration 映射
     * @return 当前构建器实例（链式调用）
     */
    public FallbackCacheManagerBuilder withCacheConfigurations(Map<String, RedisCacheConfiguration> cacheConfigurations) {
        this.cacheConfigurations = cacheConfigurations;
        return this;
    }

    /**
     * 设置 Redis 缓存默认配置
     *
     * @param defaultConfiguration 默认 RedisCacheConfiguration
     * @return 当前构建器实例
     */
    public FallbackCacheManagerBuilder withDefaultConfiguration(RedisCacheConfiguration defaultConfiguration) {
        this.defaultConfiguration = defaultConfiguration;
        return this;
    }

    /**
     * 设置 Caffeine 本地缓存最大容量
     *
     * @param maxSize 最大条目数
     * @return 当前构建器实例
     */
    public FallbackCacheManagerBuilder caffeineMaxSize(int maxSize) {
        this.caffeineMaxSize = maxSize;
        return this;
    }

    /**
     * 设置 Caffeine 本地缓存过期时间
     *
     * @param ttl 写后过期时间
     * @return 当前构建器实例
     */
    public FallbackCacheManagerBuilder caffeineTtl(Duration ttl) {
        this.caffeineTtl = ttl;
        return this;
    }

    /**
     * 设置是否启用事务感知
     *
     * @param transactionAware true 开启事务感知
     * @return 当前构建器实例
     */
    public FallbackCacheManagerBuilder transactionAware(boolean transactionAware) {
        this.transactionAware = transactionAware;
        return this;
    }

    /**
     * 设置缓存失效消息生产者
     *
     * @param invalidateProducer MQ 消息生产者
     * @return 当前构建器实例
     */
    public FallbackCacheManagerBuilder invalidateProducer(CacheInvalidateProducer invalidateProducer) {
        this.invalidateProducer = invalidateProducer;
        return this;
    }

    /**
     * 设置 Redis 恢复后延迟清除本地缓存的秒数
     *
     * @param seconds 延迟秒数
     * @return 当前构建器实例
     */
    public FallbackCacheManagerBuilder recoveryLocalCacheDelaySeconds(int seconds) {
        this.recoveryLocalCacheDelaySeconds = seconds;
        return this;
    }

    /**
     * 设置 Redis 恢复后批量清空 Redis 缓存的间隔毫秒数
     *
     * @param ms 间隔毫秒数
     * @return 当前构建器实例
     */
    public FallbackCacheManagerBuilder recoveryBatchClearIntervalMs(int ms) {
        this.recoveryBatchClearIntervalMs = ms;
        return this;
    }

    /**
     * 构建 FallbackCacheManager 实例
     *
     * <p>构建流程：</p>
     * <ol>
     *   <li>使用 RedisCacheWriter 创建 RedisCacheManager</li>
     *   <li>应用缓存配置（初始配置、默认配置、事务感知）</li>
     *   <li>创建 FallbackCacheManager 并注入所有配置</li>
     *   <li>设置 MQ 消息生产者（如果有）</li>
     * </ol>
     *
     * @return 配置完成的 FallbackCacheManager 实例
     */
    public FallbackCacheManager build() {
        log.info("开始构建 FallbackCacheManager");

        // 使用 lockingRedisCacheWriter 创建 RedisCacheManager，支持分布式锁
        RedisCacheManager.RedisCacheManagerBuilder redisCacheManagerBuilder = RedisCacheManager
                .builder(RedisCacheWriter.lockingRedisCacheWriter(connectionFactory));
        if (cacheConfigurations != null && !cacheConfigurations.isEmpty()) {
            redisCacheManagerBuilder.withInitialCacheConfigurations(cacheConfigurations);
        }
        if (defaultConfiguration != null) {
            redisCacheManagerBuilder.cacheDefaults(defaultConfiguration);
        }
        if (transactionAware) {
            redisCacheManagerBuilder.transactionAware();
        }
        // 构建 RedisCacheManager 并初始化
        RedisCacheManager redisCacheManager = redisCacheManagerBuilder.build();
        redisCacheManager.afterPropertiesSet();

        // 创建 FallbackCacheManager，包装 RedisCacheManager + Caffeine 降级能力
        FallbackCacheManager fallbackCacheManager = new FallbackCacheManager(
                redisCacheManager, healthChecker, caffeineMaxSize, caffeineTtl,
                recoveryLocalCacheDelaySeconds, recoveryBatchClearIntervalMs);
        if (invalidateProducer != null) {
            fallbackCacheManager.setInvalidateProducer(invalidateProducer);
        }
        log.info("FallbackCacheManager 构建完成: caffeineMaxSize={}, caffeineTtl={}s",
                caffeineMaxSize, caffeineTtl.getSeconds());
        return fallbackCacheManager;
    }
}
