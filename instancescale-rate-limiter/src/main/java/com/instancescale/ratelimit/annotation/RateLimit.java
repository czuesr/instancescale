package com.instancescale.ratelimit.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 方法级限流注解。
 * <p>
 * 按 key 在时间窗口内允许 {@link #limit()} 次调用，超出抛出
 * {@link com.instancescale.ratelimit.exception.RateLimitExceededException}（Web 应用自动转 429）。
 * </p>
 * <p>
 * key 支持 SpEL 表达式：变量为 {@code p0..pN}（方法参数索引）和参数名。
 * 不含表达式的字面量直接作为 key。
 * </p>
 *
 * <p>典型用法：{@code @RateLimit(key = "'chat:' + #id", limit = 20, windowSeconds = 60)}</p>
 *
 * <pre>
 * {@literal @}RateLimit(key = "'chat:' + #id", limit = 20, windowSeconds = 60)
 * public Flux&lt;String&gt; chat(ChatReqDTO req) { ... }
 * </pre>
 *
 * @author InstanceScale
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RateLimit {

    /**
     * 限流 key（SpEL 表达式或字面量）。必填且不可为空。
     */
    String key();

    /**
     * 窗口内允许的最大调用次数。
     */
    int limit() default 100;

    /**
     * 时间窗口大小（秒）。
     */
    long windowSeconds() default 60;

    /**
     * 超限时的提示信息。
     */
    String message() default "请求过于频繁，请稍后再试";
}