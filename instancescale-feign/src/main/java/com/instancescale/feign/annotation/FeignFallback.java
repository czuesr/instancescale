package com.instancescale.feign.annotation;

import java.lang.annotation.*;

/**
 * Feign 方法级降级注解
 * ============================================================
 * 标注在 Feign Client 接口的方法上，声明该方法的降级行为。
 * 配合 {@link com.instancescale.feign.fallback.AbstractFallbackFactory} 使用，
 * 在 Feign 调用失败时执行预定义的降级逻辑。
 *
 * 与 @EnableFeignEnhance 的关系：
 * - @EnableFeignEnhance 提供全局兜底降级（TypedNullFallbackFactory）
 * - @FeignFallback 提供方法级别的降级声明（更细粒度的控制）
 *
 * 降级策略优先级：
 * 1. @FeignFallback 标注的方法级降级（最高优先级）
 * 2. @FeignClient(fallbackFactory=...) 配置的降级工厂
 * 3. TypedNullFallbackFactory 全局兜底降级（最低优先级）
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface FeignFallback {

    /**
     * 降级方法描述
     * 用于日志记录和监控告警，说明降级的原因或行为。
     */
    String value() default "";

    /**
     * 是否记录降级日志
     * 默认开启，每次触发降级时会输出 WARN 级别日志。
     * 高频降级场景可关闭以减少日志量。
     */
    boolean logEnabled() default true;

    /**
     * 降级原因（可选）
     * 用于 FeignStatisticsCollector.recordFallback() 的 reason 参数，
     * 便于在监控面板中按降级原因分组统计。
     */
    String reason() default "";
}