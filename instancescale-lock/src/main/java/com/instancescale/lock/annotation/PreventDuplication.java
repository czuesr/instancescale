package com.instancescale.lock.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 防重复提交注解。
 * <p>
 * 基于分布式锁实现，防止同一用户在短时间内对同一资源重复提交。
 * 常用于表单提交、订单创建等幂等性保护场景。
 * 切面 {@link com.instancescale.lock.aspect.PreventDuplicationAspect} 会在方法执行前
 * 尝试获取锁，若获取失败则说明上一次请求正在处理中，直接抛出异常。
 * </p>
 *
 * <p>防重复提交机制:</p>
 * <ul>
 *     <li>基于 Redisson 分布式锁实现，确保在分布式环境下也能有效防重</li>
 *     <li>锁的 Key 由方法参数动态生成，支持按用户、订单等维度防重</li>
 *     <li>锁有过期时间，避免异常情况下锁无法释放导致死锁</li>
 *     <li>获取锁失败时立即抛出异常，不等待</li>
 * </ul>
 *
 * <p>使用示例:</p>
 * <pre>
 * &#64;PreventDuplication("#userId")
 * public void submitOrder(Long userId, Long productId) { ... }
 * </pre>
 *
 * @author InstanceScale
 * @date 2026/3/22 23:19
 * @see com.instancescale.lock.aspect.PreventDuplicationAspect
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface PreventDuplication {

    /**
     * 锁的 Key 表达式（支持 SpEL 表达式）。
     * <p>
     * 用于动态生成锁的唯一标识，以区分不同请求维度的重复提交。
     * 锁的完整 Key 格式为: {@code prefix + 全限定类名:方法名 + "::" + SpEL表达式动态值}
     * </p>
     *
     * <p>支持的 SpEL 表达式示例:</p>
     * <ul>
     *     <li>{@code "#userId"} - 直接引用方法参数</li>
     *     <li>{@code "#user.id"} - 访问参数对象的属性</li>
     *     <li>{@code "'order:' + #orderId"} - 字符串拼接生成复合 Key</li>
     * </ul>
     *
     * @return SpEL 表达式，用于动态生成锁的唯一标识
     */
    String value() default "";

    /**
     * 锁的过期时间（秒）。
     * <p>
     * 过期时间决定了防重复提交的保护窗口期。
     * 默认 30 秒，即 30 秒内同一 Key 的重复请求会被拦截。
     * 过期时间过短可能导致重复请求通过，过长可能导致正常请求被误拦截。
     * </p>
     *
     * @return 过期时间（秒），默认 30 秒
     */
    long expireSeconds() default 30;

    /**
     * 获取锁的等待时间（毫秒）。
     * <p>
     * 默认 0，即获取不到锁时立即抛出异常。
     * 防重复提交场景通常不需要等待，立即失败即可。
     * </p>
     *
     * @return 等待时间（毫秒），0 表示立即失败
     */
    long waitTimeMillis() default 0;

    /**
     * 自定义错误消息。
     * <p>
     * 当防重复提交拦截生效时，返回给用户的提示信息。
     * 可以根据业务场景自定义友好的提示文案。
     * </p>
     *
     * @return 错误提示消息，默认为"操作过于频繁，请稍后再试"
     */
    String message() default "操作过于频繁，请稍后再试";
}