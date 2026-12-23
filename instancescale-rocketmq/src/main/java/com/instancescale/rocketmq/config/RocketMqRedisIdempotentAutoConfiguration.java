package com.instancescale.rocketmq.config;

import com.instancescale.rocketmq.idempotent.IdempotentAspect;
import com.instancescale.rocketmq.idempotent.IdempotentStrategy;
import com.instancescale.rocketmq.idempotent.RedisIdempotentStrategy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Redis 幂等策略自动配置
 * <p>
 * 当 Redis 依赖存在且幂等功能启用时，自动创建基于 Redis 的幂等策略和 AOP 切面。
 * </p>
 *
 * <p>条件装配：
 * <ul>
 *   <li>classpath 存在 StringRedisTemplate（需引入 spring-data-redis）</li>
 *   <li>配置 instancescale.rocketmq.idempotent.enabled=true（默认启用）</li>
 *   <li>容器中存在 StringRedisTemplate Bean</li>
 *   <li>容器中不存在自定义 IdempotentStrategy（可通过自定义 Bean 覆盖）</li>
 * </ul>
 * </p>
 *
 * <p>幂等工作原理：
 * <ol>
 *   <li>RedisIdempotentStrategy 使用 Redis SETNX + 过期时间实现分布式锁</li>
 *   <li>IdempotentAspect 通过 AOP 拦截 @Idempotent 注解方法</li>
 *   <li>消费前 tryMarkConsuming 加锁，消费后 markConsumed 标记完成</li>
 *   <li>消费失败 markFailed 释放锁，允许重试</li>
 * </ol>
 * </p>
 *
 * <p>幂等状态机：
 * <pre>
 * NOT_CONSUMED --[tryMarkConsuming]--> CONSUMING --[markConsumed]--> CONSUMED
 *                                    CONSUMING --[markFailed]-----> NOT_CONSUMED（可重试）
 * </pre>
 * </p>
 *
 * <p>Redis Key 设计：
 * <pre>
 * key = keyPrefix + idempotentKey（如 mq:idempotent:msg_123456）
 * value = CONSUMING / CONSUMED
 * ttl = 过期时间（秒）
 * </pre>
 * </p>
 */
@Slf4j
@AutoConfiguration(after = RocketMQAutoConfiguration.class)
@ConditionalOnClass(name = "org.springframework.data.redis.core.StringRedisTemplate")
@ConditionalOnProperty(prefix = "instancescale.rocketmq.idempotent", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RocketMqRedisIdempotentAutoConfiguration {

    /**
     * 创建 Redis 幂等策略 Bean
     * <p>基于 Redis 的分布式幂等实现，使用 Lua 脚本保证原子性操作。</p>
     *
     * @param redisTemplate Redis 操作模板
     * @param properties    RocketMQ 配置（包含 key 前缀、过期时间等）
     * @return RedisIdempotentStrategy 实例
     */
    @Bean
    @ConditionalOnBean(StringRedisTemplate.class)
    @ConditionalOnMissingBean(IdempotentStrategy.class)
    public IdempotentStrategy redisIdempotentStrategy(StringRedisTemplate redisTemplate, RocketMQProperties properties) {
        log.info("[MQ] 创建 Redis 幂等策略");
        return new RedisIdempotentStrategy(redisTemplate, properties);
    }

    /**
     * 创建幂等切面 Bean
     * <p>通过 AOP 拦截 @Idempotent 注解的方法，自动完成幂等检查。</p>
     *
     * @param idempotentStrategy 幂等策略
     * @param properties         RocketMQ 配置
     * @return IdempotentAspect 实例
     */
    @Bean
    @ConditionalOnBean(IdempotentStrategy.class)
    @ConditionalOnMissingBean
    public IdempotentAspect idempotentAspect(IdempotentStrategy idempotentStrategy, RocketMQProperties properties) {
        log.info("[MQ] 创建幂等切面");
        return new IdempotentAspect(idempotentStrategy, properties);
    }
}