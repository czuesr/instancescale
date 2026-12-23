package com.instancescale.feign.annotation;

import com.instancescale.feign.config.FeignEnhanceAutoConfiguration;
import org.springframework.context.annotation.Import;

import java.lang.annotation.*;

/**
 * Feign 增强模块启用注解
 * ============================================================
 * 在启动类或配置类上标注此注解，即可激活 Feign 增强模块的所有功能：
 * - 重试机制（EnhancedRetryer，指数退避 + 抖动）
 * - 熔断器（Resilience4j CircuitBreaker）
 * - 统计收集（Metrics + 自定义 ServiceStatistics）
 * - 请求/响应拦截器（链路追踪、调用方标记）
 * - 全局兜底降级（TypedNullFallbackFactory）
 *
 * 工作原理：
 * 通过 @Import(FeignEnhanceAutoConfiguration.class) 导入自动配置类，
 * 该类内部使用 @ConditionalOnProperty 控制各子功能的开关。
 *
 * 使用示例：
 *   @SpringBootApplication
 *   @EnableFeignEnhance(enableRetry = true, enableCircuitBreaker = true)
 *   public class Application { ... }
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Import(FeignEnhanceAutoConfiguration.class)
public @interface EnableFeignEnhance {

    /**
     * 是否启用重试功能
     * 启用后会注册 EnhancedRetryer Bean，支持指数退避重试策略。
     * 可通过 instancescale.feign.retry.* 配置重试参数。
     */
    boolean enableRetry() default true;

    /**
     * 是否启用熔断器
     * 启用后会注册 CircuitBreakerRegistry 和 TimeLimiterRegistry，
     * 基于 Resilience4j 实现服务降级保护。
     * 可通过 instancescale.feign.circuit-breaker.* 配置熔断参数。
     */
    boolean enableCircuitBreaker() default true;

    /**
     * 是否启用统计收集
     * 启用后会注册 FeignStatisticsCollector，采集 Feign 调用的成功/失败/耗时/降级等指标。
     * 可通过 instancescale.feign.statistics.* 配置统计参数。
     */
    boolean enableStatistics() default true;
}