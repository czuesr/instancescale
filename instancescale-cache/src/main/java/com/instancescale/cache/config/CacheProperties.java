package com.instancescale.cache.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 缓存配置属性类
 *
 * <p>通过 instancescale.cache 前缀在 application.yml 中配置缓存相关参数。</p>
 *
 * <p>配置结构示例：</p>
 * <pre>
 * instancescale:
 *   cache:
 *     enabled: true
 *     redis:
 *       key-prefix: "app:"
 *       ttl-seconds: 600
 *       ttl-random-offset: 100
 *     caffeine:
 *       max-size: 10000
 *       ttl-seconds: 600
 *     fallback:
 *       health-check-interval: 10000
 *       recovery:
 *         local-cache-delay-seconds: 30
 *         batch-clear-interval-ms: 100
 *     mq:
 *       enabled: false
 *       topic: "cache-invalidate-topic"
 *       consumer-group: "cache-invalidate-consumer-group"
 * </pre>
 *
 * <p>各配置组说明：</p>
 * <ul>
 *   <li><b>redis</b> - Redis 缓存配置：key 前缀、TTL、TTL 随机偏移量</li>
 *   <li><b>caffeine</b> - Caffeine 本地缓存配置：最大容量、过期时间</li>
 *   <li><b>fallback</b> - 降级配置：健康检查间隔、恢复策略参数</li>
 *   <li><b>mq</b> - MQ 消息配置：是否启用、topic、消费组</li>
 * </ul>
 */
@Data
@ConfigurationProperties(prefix = "instancescale.cache")
public class CacheProperties {

    /** 是否启用缓存功能，默认 true */
    private boolean enabled = true;

    /** Redis 缓存配置 */
    private RedisConfig redis = new RedisConfig();

    /** Caffeine 本地缓存配置 */
    private CaffeineConfig caffeine = new CaffeineConfig();

    /** 降级配置 */
    private FallbackConfig fallback = new FallbackConfig();

    /** MQ 消息配置 */
    private MqConfig mq = new MqConfig();

    /**
     * Redis 缓存配置
     *
     * <p>控制 Redis 缓存的 key 前缀、TTL 等参数。</p>
     */
    @Data
    public static class RedisConfig {
        /** Redis 缓存 key 前缀，最终格式为 {prefix}{cacheName}:{key} */
        private String keyPrefix = "instancescale:";

        /** Redis 缓存 TTL（秒），默认 600 秒（10 分钟） */
        private int ttlSeconds = 600;

        /**
         * TTL 随机偏移量（秒）
         *
         * <p>实际 TTL = ttlSeconds + random(0, ttlRandomOffset)。
         * 引入随机偏移是为了避免大量缓存同时过期造成的"缓存雪崩"效应。</p>
         */
        private int ttlRandomOffset = 100;
    }

    /**
     * Caffeine 本地缓存配置
     */
    @Data
    public static class CaffeineConfig {
        /** Caffeine 缓存最大条目数，默认 10000 */
        private int maxSize = 10000;

        /** Caffeine 缓存写后过期时间（秒），默认 600 秒 */
        private int ttlSeconds = 600;
    }

    /**
     * 降级配置
     */
    @Data
    public static class FallbackConfig {
        /** Redis 健康检查间隔（毫秒），默认 10000ms（10 秒） */
        private int healthCheckInterval = 10000;

        /** Redis 恢复策略配置 */
        private RecoveryConfig recovery = new RecoveryConfig();
    }

    /**
     * Redis 恢复策略配置
     */
    @Data
    public static class RecoveryConfig {
        /** Redis 恢复后延迟清除本地缓存的秒数，默认 30 秒 */
        private int localCacheDelaySeconds = 30;

        /** Redis 恢复后批量清空各缓存区域的间隔毫秒数，默认 100ms */
        private int batchClearIntervalMs = 100;
    }

    /**
     * MQ 消息配置
     */
    @Data
    public static class MqConfig {
        /** 是否启用 MQ 缓存失效广播，默认 false */
        private boolean enabled = false;

        /** 缓存失效消息的 RocketMQ topic */
        private String topic = "cache-invalidate-topic";

        /** 缓存失效消息的 RocketMQ 消费组 */
        private String consumerGroup = "cache-invalidate-consumer-group";
    }
}
