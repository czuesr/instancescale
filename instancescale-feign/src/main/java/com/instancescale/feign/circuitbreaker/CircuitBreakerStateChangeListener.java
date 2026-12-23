package com.instancescale.feign.circuitbreaker;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.circuitbreaker.event.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;

/**
 * 熔断器状态变更监听器
 * ============================================================
 * 监听 Resilience4j CircuitBreaker 的所有事件，包括：
 * - 状态转换（CLOSED ↔ OPEN ↔ HALF_OPEN）
 * - 调用成功/失败
 * - 忽略的错误（不计入失败率的异常）
 * - 重置事件
 * - 调用被拒绝（OPEN 状态拦截）
 * - 慢调用率超阈值
 * - 失败率超阈值
 *
 * 事件驱动架构：
 * ┌────────────────────────────────────────────────────────┐
 * │  CircuitBreaker                                         │
 * │    └── getEventPublisher()                             │
 * │         ├── onStateTransition  → 状态变更               │
 * │         ├── onSuccess          → 调用成功               │
 * │         ├── onError            → 调用失败               │
 * │         ├── onIgnoredError     → 忽略的错误             │
 * │         ├── onReset            → 熔断器重置             │
 * │         ├── onCallNotPermitted → 调用被拒绝             │
 * │         ├── onSlowCallRateExceeded → 慢调用率超阈值      │
 * │         └── onFailureRateExceeded  → 失败率超阈值       │
 * └────────────────────────────────────────────────────────┘
 *
 * 用途：
 * 1. 通过日志记录熔断器状态变化（运维告警）
 * 2. 通过 Spring ApplicationEvent 发布状态变更事件
 * 3. 通知下游监控系统（如 Prometheus AlertManager）
 *
 * @author instancescale
 */
@Slf4j
public class CircuitBreakerStateChangeListener {

    /** Spring 事件发布器，用于发布熔断器状态变更事件 */
    private final ApplicationEventPublisher eventPublisher;

    public CircuitBreakerStateChangeListener(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    /**
     * 为所有现有熔断器和未来新增的熔断器注册事件监听器
     * 【事件驱动架构】
     * 1. 先为已存在的所有熔断器注册监听（遍历 getAllCircuitBreakers()）
     * 2. 再为未来新增的熔断器注册监听（通过 getEventPublisher().onEntryAdded()）
     *    这样动态创建的熔断器也能自动获得事件监听
     */
    public void registerListeners(CircuitBreakerRegistry registry) {
        // 为已存在的所有熔断器注册监听
        registry.getAllCircuitBreakers().forEach(this::registerListener);
        // 为未来新增的熔断器注册监听（动态注册场景，如运行时创建新的熔断器）
        registry.getEventPublisher().onEntryAdded(event -> registerListener(event.getAddedEntry()));
    }

    /**
     * 为单个熔断器注册所有事件监听器
     * 使用链式调用注册 8 种事件处理器，覆盖熔断器全生命周期。
     * 
     * 事件处理策略：
     * - 状态转换：WARN 日志 + Spring ApplicationEvent（核心运维事件）
     * - 调用成功：DEBUG 日志（生产环境关闭以减少日志量）
     * - 调用失败：WARN 日志（便于及时发现问题）
     * - 被拒绝/超阈值：WARN 日志（触发运维告警）
     */
    private void registerListener(CircuitBreaker circuitBreaker) {
        circuitBreaker.getEventPublisher()
                .onStateTransition(this::onStateTransition)       // 状态转换（CLOSED↔OPEN↔HALF_OPEN）
                .onSuccess(this::onSuccess)                       // 调用成功（更新成功计数）
                .onError(this::onError)                           // 调用失败（更新失败计数）
                .onIgnoredError(this::onIgnoredError)             // 被忽略的错误（不计入失败率）
                .onReset(this::onReset)                           // 熔断器被手动重置
                .onCallNotPermitted(this::onCallNotPermitted)     // 调用被拒绝（OPEN 状态拦截）
                .onSlowCallRateExceeded(this::onSlowCallRateExceeded) // 慢调用率超阈值
                .onFailureRateExceeded(this::onFailureRateExceeded);  // 失败率超阈值（触发熔断）
    }

    /**
     * 熔断器状态转换事件处理
     * 【核心运维事件】记录 WARN 日志 + 发布 Spring 应用事件
     * 
     * 状态转换路径：
     * CLOSED → OPEN:   失败率超阈值，开始熔断（拒绝所有调用）
     * OPEN → HALF_OPEN: 等待超时后，允许少量调用探测服务恢复
     * HALF_OPEN → CLOSED: 探测成功，服务恢复正常
     * HALF_OPEN → OPEN: 探测失败，继续熔断
     */
    private void onStateTransition(CircuitBreakerOnStateTransitionEvent event) {
        log.warn("[feign][circuit-breaker] 状态变更 | name={} from={} to={}",
                event.getCircuitBreakerName(),
                event.getStateTransition().getFromState(),
                event.getStateTransition().getToState());

        // 发布 Spring ApplicationEvent，下游可监听此事件触发告警/通知
        // 使用示例：@EventListener 注解监听 FeignCircuitBreakerStateChangedEvent
        eventPublisher.publishEvent(new FeignCircuitBreakerStateChangedEvent(
                event.getCircuitBreakerName(),
                event.getStateTransition().getFromState().name(),
                event.getStateTransition().getToState().name()
        ));
    }

    /** 调用成功事件（DEBUG 级别，避免日志量过大） */
    private void onSuccess(CircuitBreakerOnSuccessEvent event) {
        if (log.isDebugEnabled()) {
            log.info("[feign][circuit-breaker] 调用成功 | name={} duration={}ms",
                    event.getCircuitBreakerName(),
                    event.getElapsedDuration().toMillis());
        }
    }

    /** 调用失败事件（WARN 级别） */
    private void onError(CircuitBreakerOnErrorEvent event) {
        log.warn("[feign][circuit-breaker] 调用失败 | name={} duration={}ms error={}",
                event.getCircuitBreakerName(),
                event.getElapsedDuration().toMillis(),
                event.getThrowable().getMessage());
    }

    /** 忽略的错误（不计入熔断器失败率统计） */
    private void onIgnoredError(CircuitBreakerOnIgnoredErrorEvent event) {
        log.info("[feign][circuit-breaker] 忽略错误 | name={} error={}",
                event.getCircuitBreakerName(),
                event.getThrowable().getMessage());
    }

    /** 熔断器被手动重置 */
    private void onReset(CircuitBreakerOnResetEvent event) {
        log.info("[feign][circuit-breaker] 已重置 | name={}", event.getCircuitBreakerName());
    }

    /** 调用被拒绝（熔断器处于 OPEN 状态，不允许新调用通过） */
    private void onCallNotPermitted(CircuitBreakerOnCallNotPermittedEvent event) {
        log.warn("[feign][circuit-breaker] 调用被拒绝(OPEN) | name={}", event.getCircuitBreakerName());
    }

    /** 慢调用率超过配置阈值（可能触发熔断） */
    private void onSlowCallRateExceeded(CircuitBreakerOnSlowCallRateExceededEvent event) {
        log.warn("[feign][circuit-breaker] 慢调用率超阈值 | name={}", event.getCircuitBreakerName());
    }

    /** 失败率超过配置阈值（会触发熔断，状态从 CLOSED 转为 OPEN） */
    private void onFailureRateExceeded(CircuitBreakerOnFailureRateExceededEvent event) {
        log.warn("[feign][circuit-breaker] 失败率超阈值 | name={}", event.getCircuitBreakerName());
    }

    /**
     * 熔断器状态变更事件（自定义 Spring Event）
     * 通过 ApplicationEventPublisher 发布，下游监听器可订阅此事件。
     *
     * 使用示例：
     *   @EventListener
     *   public void onCircuitBreakerChanged(FeignCircuitBreakerStateChangedEvent event) {
     *       alertService.send("熔断器 " + event.circuitBreakerName() + " 状态变更");
     *   }
     */
    public record FeignCircuitBreakerStateChangedEvent(
            String circuitBreakerName,
            String fromState,
            String toState
    ) {
    }
}
