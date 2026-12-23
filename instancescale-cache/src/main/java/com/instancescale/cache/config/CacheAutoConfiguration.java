package com.instancescale.cache.config;

import com.instancescale.cache.core.RedisHealthChecker;
import com.instancescale.cache.sync.CacheInvalidateProducer;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.scheduling.annotation.EnableScheduling;

import lombok.extern.slf4j.Slf4j;

/**
 * 缓存基础自动配置类
 *
 * <p>负责创建缓存基础设施 Bean：RedisHealthChecker 和 CacheInvalidateProducer。
 * 这些 Bean 被 CacheManagerAutoConfiguration 中的 FallbackCacheManager 依赖。</p>
 *
 * <p>配置策略：采用条件注解按需创建 Bean：</p>
 * <ul>
 *   <li>RedisHealthChecker - 仅在 classpath 中存在 RedisConnectionFactory 时创建</li>
 *   <li>CacheInvalidateProducer - 仅在 RocketMQ 可用且 instancescale.cache.mq.enabled=true 时创建</li>
 * </ul>
 *
 * <p>启动条件：instancescale.cache.enabled=true（默认 true）</p>
 */
@Slf4j
@AutoConfiguration
@EnableScheduling
@EnableConfigurationProperties(CacheProperties.class)
@ConditionalOnProperty(prefix = "instancescale.cache", name = "enabled", havingValue = "true", matchIfMissing = true)
public class CacheAutoConfiguration {

    /**
     * Redis 健康检查器配置
     *
     * <p>仅当 classpath 中存在 RedisConnectionFactory（即引入了 spring-boot-starter-data-redis）时创建。
     * RedisHealthChecker 是缓存降级机制的核心组件。</p>
     */
    @Configuration
    @ConditionalOnClass(RedisConnectionFactory.class)
    public static class RedisConfiguration {

        /**
         * 创建 RedisHealthChecker Bean
         *
         * @param redisConnectionFactory Redis 连接工厂
         * @return RedisHealthChecker 实例
         */
        @Bean
        @ConditionalOnMissingBean
        public RedisHealthChecker redisHealthChecker(RedisConnectionFactory redisConnectionFactory) {
            log.info("创建 RedisHealthChecker");
            return new RedisHealthChecker(redisConnectionFactory);
        }
    }

    /**
     * MQ 消息配置
     *
     * <p>仅当 classpath 中存在 RocketMQTemplate 且 instancescale.cache.mq.enabled=true 时创建。
     * CacheInvalidateProducer 用于多实例间广播缓存失效消息。</p>
     */
    @Configuration
    @ConditionalOnClass(RocketMQTemplate.class)
    @ConditionalOnProperty(prefix = "instancescale.cache.mq", name = "enabled", havingValue = "true")
    public static class MqConfiguration {

        /**
         * 创建 CacheInvalidateProducer Bean
         *
         * @param rocketMQTemplate RocketMQ 消息模板
         * @param healthChecker    Redis 健康检查器
         * @param properties       缓存配置属性（用于获取 MQ topic）
         * @return CacheInvalidateProducer 实例
         */
        @Bean
        @ConditionalOnMissingBean
        public CacheInvalidateProducer cacheInvalidateProducer(RocketMQTemplate rocketMQTemplate,
                                                               RedisHealthChecker healthChecker,
                                                               CacheProperties properties) {
            String topic = properties.getMq().getTopic();
            log.info("创建 CacheInvalidateProducer, topic: {}", topic);
            return new CacheInvalidateProducer(rocketMQTemplate, healthChecker, topic);
        }
    }
}
