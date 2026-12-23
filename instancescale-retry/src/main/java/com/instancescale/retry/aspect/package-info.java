/**
 * {@code @AutoRetry} 切面。
 * <p>
 * 按注解参数缓存 {@code RetryTemplate}。支持固定退避，以及指数退避加抖动。
 * 没有 fallback 时，重试耗尽后抛出原始异常。行为见仓库根 {@code CAPABILITY.md}。
 */
package com.instancescale.retry.aspect;
