package com.instancescale.retry.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 自动重试：指数退避 + 可选抖动，避免打点同步雪崩。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AutoRetry {

    /** 最大尝试次数（含首次），默认 3 */
    int maxAttempts() default 3;

    /** 初始退避（毫秒），默认 1000 */
    long backoff() default 1000;

    /** 退避倍数；&gt;1 启用指数退避，默认 2.0 */
    double multiplier() default 2.0;

    /** 最大退避（毫秒），默认 30000 */
    long maxBackoff() default 30_000;

    /** 是否在退避上叠加随机抖动，默认 true */
    boolean jitter() default true;

    /** 可重试异常类型 */
    Class<? extends Throwable>[] retryFor() default {Exception.class};

    /** 同签名降级方法名；空表示直接抛出最后一次异常 */
    String fallback() default "";
}
