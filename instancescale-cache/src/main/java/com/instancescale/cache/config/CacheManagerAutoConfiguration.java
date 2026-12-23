package com.instancescale.cache.config;

import tools.jackson.databind.ObjectMapper;
import com.instancescale.cache.core.FallbackCacheManagerBuilder;
import com.instancescale.cache.core.RedisHealthChecker;
import com.instancescale.cache.serializer.RedisCacheObjectMapperFactory;
import com.instancescale.cache.serializer.TypedJsonRedisSerializer;
import com.instancescale.cache.sync.CacheInvalidateProducer;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 缓存管理器自动配置类
 *
 * <p>Spring Boot 自动配置入口，负责创建和配置 FallbackCacheManager。
 * 通过 @ConditionalOnProperty 控制是否启用缓存功能。</p>
 *
 * <p>主要职责：</p>
 * <ul>
 *   <li>根据 CacheConfigurationProvider 注册各缓存名称的 Redis 配置</li>
 *   <li>为每个缓存配置带类型的 JSON 序列化器（支持泛型擦除的正确反序列化）</li>
 *   <li>生成 Redis 缓存 key 的前缀（支持自定义前缀）</li>
 *   <li>配置 TTL 和随机偏移量（防止缓存雪崩）</li>
 *   <li>创建 FallbackCacheManager（Redis + Caffeine 双层缓存）</li>
 * </ul>
 *
 * <p>条件注解：</p>
 * <ul>
 *   <li>@ConditionalOnProperty(instancescale.cache.enabled=true) - 启用时创建 FallbackCacheManager</li>
 *   <li>禁用时由 {@link NoOpCacheManagerAutoConfiguration} 注册 NoOpCacheManager</li>
 * </ul>
 */
@Slf4j
@AutoConfiguration
@EnableCaching
@EnableScheduling
@RequiredArgsConstructor
@EnableConfigurationProperties(CacheProperties.class)
@ConditionalOnProperty(prefix = "instancescale.cache", name = "enabled", havingValue = "true", matchIfMissing = true)
public class CacheManagerAutoConfiguration {

    /** 缓存配置属性，从 application.yml 注入 */
    private final CacheProperties cacheProperties;

    /** Jackson ObjectMapper，用于创建 Redis 序列化器 */
    private final ObjectProvider<ObjectMapper> objectMapperProvider;

    /** 缓存配置提供者（可选），用于获取各缓存名称的类型定义 */
    private final ObjectProvider<CacheConfigurationProvider> configProviderProvider;

    /**
     * 初始化回调，打印缓存模式和 key 前缀信息
     */
    @PostConstruct
    public void init() {
        if (!cacheProperties.isEnabled()) {
            log.info("缓存功能已禁用");
            return;
        }
        log.info("缓存模式：Redis + Caffeine（降级），前缀：{}", cacheProperties.getRedis().getKeyPrefix());
    }

    /**
     * 创建 FallbackCacheManager（缓存启用时）
     *
     * <p>构建流程：</p>
     * <ol>
     *   <li>获取 Caffeine 和 Recovery 配置参数</li>
     *   <li>构建各缓存名称的 RedisCacheConfiguration（含类型化序列化器）</li>
     *   <li>通过 FallbackCacheManagerBuilder 组装最终的 CacheManager</li>
     * </ol>
     *
     * @param connectionFactory Redis 连接工厂
     * @param healthChecker     Redis 健康检查器
     * @param producerProvider  MQ 消息生产者（可选）
     * @return FallbackCacheManager 实例
     */
    @Bean
    @Primary
    @ConditionalOnMissingBean(CacheManager.class)
    @ConditionalOnProperty(prefix = "instancescale.cache", name = "enabled", havingValue = "true", matchIfMissing = true)
    public CacheManager cacheManager(RedisConnectionFactory connectionFactory,
                                     RedisHealthChecker healthChecker,
                                     ObjectProvider<CacheInvalidateProducer> producerProvider) {
        log.info("创建 FallbackCacheManager（Redis + Caffeine）");
        CacheProperties.CaffeineConfig caffeineConfig = cacheProperties.getCaffeine();
        CacheProperties.RecoveryConfig recoveryConfig = cacheProperties.getFallback().getRecovery();

        // 通过 Builder 模式构建 FallbackCacheManager
        return FallbackCacheManagerBuilder.builder(connectionFactory, healthChecker)
                .withCacheConfigurations(buildCacheConfigurations())     // 各缓存的 Redis 配置
                .caffeineMaxSize(caffeineConfig.getMaxSize())            // Caffeine 最大容量
                .caffeineTtl(Duration.ofSeconds(caffeineConfig.getTtlSeconds()))  // Caffeine 过期时间
                .recoveryLocalCacheDelaySeconds(recoveryConfig.getLocalCacheDelaySeconds())  // 恢复延迟
                .recoveryBatchClearIntervalMs(recoveryConfig.getBatchClearIntervalMs())       // 恢复批量间隔
                .transactionAware(true)                                  // 启用事务感知
                .invalidateProducer(producerProvider.getIfAvailable())   // MQ 消息生产者
                .build();
    }

    /**
     * 构建各缓存名称对应的 RedisCacheConfiguration
     *
     * <p>从 CacheConfigurationProvider 获取缓存定义列表，为每个缓存创建：
     * <ul>
     *   <li>类型化的 JSON 序列化器（解决泛型擦除问题）</li>
     *   <li>自定义的 key 前缀生成策略</li>
     *   <li>带随机偏移的 TTL（防止缓存雪崩）</li>
     * </ul>
     *
     * @return 缓存名称 -> RedisCacheConfiguration 映射
     */
    private Map<String, RedisCacheConfiguration> buildCacheConfigurations() {
        CacheConfigurationProvider provider = configProviderProvider.getIfAvailable();
        if (provider == null) {
            log.warn("未找到 CacheConfigurationProvider，使用空配置");
            return new HashMap<>();
        }

        List<CacheConfigurationProvider.CacheDefinition> definitions = provider.getCacheDefinitions();
        Map<String, RedisCacheConfiguration> configMap = new HashMap<>(definitions.size());
        // 创建带时间类型支持的 ObjectMapper
        ObjectMapper objectMapper = RedisCacheObjectMapperFactory.build(objectMapperProvider.getIfAvailable());

        for (CacheConfigurationProvider.CacheDefinition definition : definitions) {
            RedisSerializer<?> serializer;
            if (definition.isList()) {
                // List 类型的缓存：构造 List<ElementType> 的泛型类型
                serializer = new TypedJsonRedisSerializer<>(objectMapper, List.class, definition.getElementType());
            } else {
                // 普通类型的缓存：直接使用 valueType
                serializer = new TypedJsonRedisSerializer<>(objectMapper,
                        objectMapper.getTypeFactory().constructType(definition.getValueType()));
            }
            // 将缓存配置放入映射
            configMap.put(definition.getCacheName(), buildBaseCacheConfiguration(serializer));
            log.debug("注册缓存：{}", definition.getCacheName());
        }

        log.info("共注册 {} 个缓存配置", configMap.size());
        return configMap;
    }

    /**
     * 构建基础 RedisCacheConfiguration
     *
     * <p>包含三个核心配置：</p>
     * <ul>
     *   <li>TTL：基础 TTL + 随机偏移量（防止缓存雪崩）</li>
     *   <li>Key 前缀：自定义前缀生成策略</li>
     *   <li>序列化器：类型化的 JSON 序列化器</li>
     * </ul>
     *
     * @param serializer 值序列化器
     * @return RedisCacheConfiguration 实例
     */
    private RedisCacheConfiguration buildBaseCacheConfiguration(RedisSerializer<?> serializer) {
        CacheProperties.RedisConfig redisConfig = cacheProperties.getRedis();
        // 计算实际 TTL：基础值 + 随机偏移（防止缓存雪崩）
        int ttl = redisConfig.getTtlSeconds() + ThreadLocalRandom.current().nextInt(Math.max(1, redisConfig.getTtlRandomOffset()));

        return RedisCacheConfiguration
                .defaultCacheConfig()
                .entryTtl(Duration.ofSeconds(ttl))                     // 设置 TTL
                .computePrefixWith(this::buildCachePrefix)             // 自定义 key 前缀
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(serializer));
    }

    /**
     * 构建 Redis 缓存 key 前缀
     *
     * <p>格式：{keyPrefix}{cacheName}:，例如 "app:user:"</p>
     *
     * <p>处理逻辑：</p>
     * <ul>
     *   <li>去除 keyPrefix 前后空格</li>
     *   <li>去除 cacheName 末尾的冒号（避免重复）</li>
     * </ul>
     *
     * @param cacheName 缓存名称
     * @return 完整的 key 前缀
     */
    private String buildCachePrefix(String cacheName) {
        String keyPrefix = cacheProperties.getRedis().getKeyPrefix();
        String normalizedPrefix = keyPrefix == null ? "" : keyPrefix.trim();
        String normalizedCacheName = cacheName;
        // 去除缓存名末尾的冒号，防止出现 "prefix::" 的情况
        while (normalizedCacheName.endsWith(":")) {
            normalizedCacheName = normalizedCacheName.substring(0, normalizedCacheName.length() - 1);
        }
        return normalizedPrefix + normalizedCacheName + ":";
    }
}
