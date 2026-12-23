package com.instancescale.feign.circuitbreaker;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.extern.slf4j.Slf4j;

import java.util.function.Supplier;

/**
 * Feign 熔断器客户端包装器
 * ============================================================
 * 基于 Resilience4j CircuitBreaker 实现的 Feign 调用保护层。
 * 将 Feign 调用包装在熔断器中，实现以下功能：
 *
 * 熔断器状态机（Resilience4j 核心机制）：
 * ┌──────────────────────────────────────────────────────────┐
 * │                                                          │
 * │   CLOSED ──── 失败率超阈值 ────> OPEN                     │
 * │     ↑                               │                    │
 * │     │                          等待超时                   │
 * │     │                               │                    │
 * │     └─── 半开调用成功 ──── HALF_OPEN ←┘                    │
 * │           半开调用失败 ────> OPEN                          │
 * └──────────────────────────────────────────────────────────┘
 *
 * 调用方式：
 * 1. execute(name, supplier, fallback) - 带降级的调用
 * 2. execute(name, supplier) - 不带降级的调用（直接抛出异常）
 *
 * 与 Feign 原生 Hystrix/Resilience4j 集成的区别：
 * - 原生集成需要 @FeignClient(fallbackFactory=...) 配置
 * - 本类提供编程式 API，更灵活，可按服务名动态选择熔断器
 *
 * @author instancescale
 */
@Slf4j
public class CircuitBreakerFeignClient {

    /** Resilience4j 熔断器注册表（管理所有熔断器实例） */
    private final CircuitBreakerRegistry circuitBreakerRegistry;

    public CircuitBreakerFeignClient(CircuitBreakerRegistry circuitBreakerRegistry) {
        this.circuitBreakerRegistry = circuitBreakerRegistry;
    }

    /**
     * 使用断路器执行调用（带降级）
     * 【核心调用方法】
     * 流程：
     * 1. 从注册表获取/创建指定名称的 CircuitBreaker 实例（按服务名隔离）
     * 2. 通过 circuitBreaker.executeSupplier() 包装调用逻辑
     *    - CLOSED 状态：正常执行，统计成功/失败率
     *    - OPEN 状态：直接执行 fallback，不发起实际调用
     *    - HALF_OPEN 状态：允许少量调用通过，探测服务是否恢复
     * 3. 如果调用异常，执行 fallback 并记录到熔断器指标
     *
     * Resilience4j 熔断器工作原理：
     * - 滑动窗口统计调用成功率
     * - 失败率超过阈值 → CLOSED → OPEN（熔断）
     * - OPEN 状态等待超时 → HALF_OPEN（半开）
     * - HALF_OPEN 调用成功 → CLOSED（恢复）
     * - HALF_OPEN 调用失败 → OPEN（继续熔断）
     */
    public <T> T execute(String circuitBreakerName, Supplier<T> supplier, Supplier<T> fallback) {
        // 从注册表获取/创建熔断器实例（每个服务名对应一个独立实例）
        CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker(circuitBreakerName);
        try {
            // executeSupplier 会自动统计成功/失败/慢调用，更新熔断器状态
            return circuitBreaker.executeSupplier(() -> {
                try {
                    // 执行实际的 Feign 调用（通过 Supplier 延迟执行）
                    return supplier.get();
                } catch (Exception e) {
                    log.error("[feign][circuit-breaker] 调用失败 | name={}", circuitBreakerName, e);
                    throw e;
                }
            });
        } catch (Exception e) {
            // 触发降级：可能是 OPEN 状态拦截，也可能是调用异常
            log.warn("[feign][circuit-breaker] 触发降级 | name={} state={} error={}", circuitBreakerName, circuitBreaker.getState(), e.getMessage());
            return fallback.get();
        }
    }

    /**
     * 使用熔断器执行调用（无降级）
     * 调用失败时直接抛出异常，由上层处理。
     * 适用于调用方自行处理异常的场景。
     *
     * @param circuitBreakerName 熔断器名称
     * @param supplier           调用逻辑
     * @param <T>                返回类型
     * @return 调用结果
     */
    public <T> T execute(String circuitBreakerName, Supplier<T> supplier) {
        CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker(circuitBreakerName);
        try {
            return circuitBreaker.executeSupplier(supplier);
        } catch (Exception e) {
            log.error("[feign][circuit-breaker] 调用失败（无降级）| name={} state={}", circuitBreakerName, circuitBreaker.getState(), e);
            throw e;
        }
    }

    /**
     * 获取熔断器当前状态
     * 用于运维监控和健康检查。
     *
     * @param circuitBreakerName 熔断器名称
     * @return 熔断器状态（CLOSED/OPEN/HALF_OPEN）
     */
    public CircuitBreaker.State getState(String circuitBreakerName) {
        return circuitBreakerRegistry.circuitBreaker(circuitBreakerName).getState();
    }

    /**
     * 获取熔断器运行时指标
     * 包含成功/失败次数、失败率、慢调用率等核心指标。
     * 用于运维监控和 Actuator Endpoint 展示。
     *
     * 指标含义：
     * - successfulCalls: 成功调用次数（CLOSED/HALF_OPEN 状态下统计）
     * - failedCalls: 失败调用次数（计入失败率计算）
     * - failureRate: 失败率百分比（超过阈值触发 CLOSED→OPEN）
     * - slowCallRate: 慢调用率百分比（超过阈值也可触发熔断）
     * - notPermittedCalls: 被拒绝的调用次数（OPEN 状态下所有调用被拦截）
     */
    public CircuitBreakerMetrics getMetrics(String circuitBreakerName) {
        CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker(circuitBreakerName);
        // 获取熔断器内部指标快照（线程安全的不可变数据）
        CircuitBreaker.Metrics metrics = circuitBreaker.getMetrics();
        return new CircuitBreakerMetrics(
                circuitBreakerName,
                circuitBreaker.getState().name(),
                metrics.getNumberOfSuccessfulCalls(),
                metrics.getNumberOfFailedCalls(),
                metrics.getFailureRate(),
                metrics.getSlowCallRate(),
                metrics.getNumberOfNotPermittedCalls()
        );
    }

    /**
     * 重置熔断器状态
     * 将熔断器从 OPEN 强制重置为 CLOSED，用于运维干预。
     * 注意：如果底层问题未解决，重置后会很快再次打开。
     *
     * @param circuitBreakerName 熔断器名称
     */
    public void reset(String circuitBreakerName) {
        circuitBreakerRegistry.circuitBreaker(circuitBreakerName).reset();
        log.info("[feign][circuit-breaker] 已重置 | name={}", circuitBreakerName);
    }

    /**
     * 熔断器指标数据记录（Java Record）
     * 不可变的指标快照，用于监控面板和运维 API 展示。
     */
    public record CircuitBreakerMetrics(
            /** 熔断器名称 */
            String name,
            /** 当前状态（CLOSED/OPEN/HALF_OPEN） */
            String state,
            /** 成功调用次数 */
            int successfulCalls,
            /** 失败调用次数 */
            int failedCalls,
            /** 失败率百分比（触发熔断的阈值） */
            float failureRate,
            /** 慢调用率百分比 */
            float slowCallRate,
            /** 被拒绝的调用次数（OPEN 状态下的拦截数） */
            long notPermittedCalls
    ) {
    }
}
