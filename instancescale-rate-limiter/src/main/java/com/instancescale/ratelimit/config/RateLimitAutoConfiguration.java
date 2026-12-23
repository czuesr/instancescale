package com.instancescale.ratelimit.config;

import com.instancescale.ratelimit.aop.RateLimitAspect;
import com.instancescale.ratelimit.core.InMemoryRateLimiter;
import com.instancescale.ratelimit.core.RedisRateLimiter;
import com.instancescale.ratelimit.core.RedisSlidingWindowRateLimiter;
import com.instancescale.ratelimit.spi.RateLimiter;
import com.instancescale.ratelimit.web.RateLimitAdvice;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 限流模块自动装配类。
 * <p>
 * 在 {@code instancescale.ratelimit.enabled=true}（默认 true）时激活，
 * 自动注册以下组件：
 * <ul>
 *   <li>{@link RateLimiter} — 根据配置模式创建内存或 Redis 限流器</li>
 *   <li>{@link RateLimitAspect} — @RateLimit 注解切面</li>
 *   <li>{@link RateLimitAdvice} — 429 异常处理器（仅 Web 应用）</li>
 * </ul>
 * </p>
 *
 * @author InstanceScale
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "instancescale.ratelimit", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(RateLimitProperties.class)
public class RateLimitAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(RateLimitAutoConfiguration.class);

    /**
     * 创建限流器 Bean。
     * <p>
     * 根据 {@link RateLimitProperties#getMode()} 决定创建 Redis 还是内存限流器。
     * 当配置为 Redis 但 StringRedisTemplate 不可用时，自动降级为内存限流器。
     * </p>
     *
     * @param properties   限流配置
     * @param redisProvider Redis 模板提供者（可选）
     * @return {@link RateLimiter} 实例
     */
    @Bean
    public RateLimiter rateLimiter(RateLimitProperties properties, ObjectProvider<StringRedisTemplate> redisProvider) {
        if (properties.getMode() == RateLimitProperties.LimitMode.REDIS) {
            StringRedisTemplate redisTemplate = redisProvider.getIfAvailable();
            if (redisTemplate != null) {
                if (properties.getAlgorithm() == RateLimitProperties.Algorithm.FIXED) {
                    log.info("Using RedisRateLimiter (FIXED window), failOpen={}", properties.isFailOpen());
                    return new RedisRateLimiter(redisTemplate, "instancescale:ratelimit:", properties.isFailOpen());
                }
                log.info("Using RedisSlidingWindowRateLimiter, failOpen={}", properties.isFailOpen());
                return new RedisSlidingWindowRateLimiter(
                        redisTemplate, "instancescale:ratelimit:sw:", properties.isFailOpen());
            }
            log.warn("instancescale.ratelimit.mode=redis but StringRedisTemplate not found, falling back to InMemoryRateLimiter");
        }
        return new InMemoryRateLimiter();
    }

    /**
     * 创建限流切面 Bean。
     *
     * @param rateLimiter 限流器实例
     * @return {@link RateLimitAspect} 实例
     */
    @Bean
    public RateLimitAspect rateLimitAspect(RateLimiter rateLimiter, ObjectProvider<MeterRegistry> meterRegistry) {
        return new RateLimitAspect(rateLimiter, meterRegistry.getIfAvailable());
    }

    /**
     * 创建限流异常处理器 Bean（仅 Web 应用）。
     *
     * @return {@link RateLimitAdvice} 实例
     */
    @Bean
    @ConditionalOnWebApplication
    @ConditionalOnClass(RestControllerAdvice.class)
    @ConditionalOnMissingBean
    public RateLimitAdvice rateLimitAdvice() {
        return new RateLimitAdvice();
    }
}