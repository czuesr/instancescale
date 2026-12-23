package com.instancescale.rocketmq.annotation;

import java.lang.annotation.*;

/**
 * 幂等注解
 * <p>
 * 标注在消息消费方法上，通过 AOP 自动完成幂等检查。
 * 基于 Redis 的分布式锁实现，保证同一消息在分布式环境下不被重复消费。
 * </p>
 *
 * <p>使用示例：
 * <pre>
 * {@literal @}Idempotent(keyExpression = "#message.messageId")
 * public void handleMessage(OrderDTO order, MessageContext context) {
 *     // 业务处理（自动幂等，同一消息不会重复执行）
 * }
 * </pre>
 * </p>
 *
 * <p>幂等流程：
 * <ol>
 *   <li>解析 SpEL 表达式获取幂等 key</li>
 *   <li>尝试获取消费锁（tryMarkConsuming）</li>
 *   <li>获取成功：执行业务方法 -> 标记已消费（markConsumed）</li>
 *   <li>获取失败：判断是否已消费 -> 已消费则跳过/抛异常；消费中则抛出异常触发重试</li>
 * </ol>
 * </p>
 */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Idempotent {

    /**
     * 幂等 key 的 SpEL 表达式
     * <p>
     * 支持 Spring Expression Language (SpEL) 表达式。
     * 默认使用消息的 messageId 作为幂等 key。
     * </p>
     *
     * <p>SpEL 表达式示例：
     * <ul>
     *   <li>#message.messageId - 使用消息的 messageId（默认）</li>
     *   <li>#message.body.orderId - 使用消息体中的 orderId 字段</li>
     *   <li>#context.topic - 使用消息上下文中的 topic 字段</li>
     * </ul>
     * </p>
     *
     * @return SpEL 表达式
     */
    String keyExpression() default "#message.messageId";

    /**
     * 幂等记录过期时间（秒）
     * <p>
     * 已消费状态的过期时间，过期后幂等记录自动删除。
     * -1 表示使用全局配置（instancescale.rocketmq.idempotent.expire-seconds，默认 86400 秒 = 24 小时）。
     * </p>
     *
     * @return 过期时间（秒），-1 表示使用全局配置
     */
    long expireSeconds() default -1;

    /**
     * 消费中状态的过期时间（秒）
     * <p>
     * 消费中锁的过期时间，防止消费者崩溃后锁未释放导致死锁。
     * -1 表示使用全局配置（instancescale.rocketmq.idempotent.consuming-expire-seconds，默认 300 秒 = 5 分钟）。
     * </p>
     *
     * @return 过期时间（秒），-1 表示使用全局配置
     */
    long consumingExpireSeconds() default -1;

    /**
     * 重复消费时是否抛出异常
     * <p>
     * false 时静默忽略重复消息（返回 null）。
     * true 时抛出 InstanceScaleException（DUPLICATE_MESSAGE）。
     * </p>
     *
     * @return 是否抛出异常
     */
    boolean throwOnDuplicate() default false;
}