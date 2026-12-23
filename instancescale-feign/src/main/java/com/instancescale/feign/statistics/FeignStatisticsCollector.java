package com.instancescale.feign.statistics;

import lombok.Getter;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Feign 调用统计收集器
 * ============================================================
 * 基于 Micrometer 指标体系，采集 Feign 调用的全维度数据。
 *
 * 指标体系：
 *   feign.client.requests       (Counter)  请求总数
 *   feign.client.duration       (Timer)    请求耗时分布（可算 P50/P95/P99）
 *   feign.client.success        (Counter)  成功请求数
 *   feign.client.failure        (Counter)  失败请求数
 *   feign.client.slow_calls     (Counter)  慢调用数
 *   feign.client.fallback       (Counter)  降级触发数
 *   feign.client.retry          (Counter)  重试次数
 *
 * 指标标签（Tags）：service / method / uri / status / reason / attempt
 *
 * URI 规范化：/api/users/123/orders/456 -> /api/users/{id}/orders/{id}
 * 防止因路径参数不同导致指标爆炸。
 *
 * @author instancescale
 */
public class FeignStatisticsCollector {
    private static final Logger log = LoggerFactory.getLogger(FeignStatisticsCollector.class);

    /** Micrometer 指标注册表（可选注入，为 null 时不采集 Prometheus 指标） */
    private final MeterRegistry meterRegistry;

    /** 指标名称前缀（如 feign.client） */
    private final String metricsPrefix;

    /** 慢调用判定阈值（毫秒），超过此耗时的调用会触发慢调用告警 */
    private final long slowCallThresholdMs;

    /** 调用方服务名称（本服务的 spring.application.name） */
    private final String callerServiceName;

    /** 按服务名分组的内存统计数据（用于 Actuator Endpoint 展示） */
    private final Map<String, ServiceStatistics> serviceStatistics = new ConcurrentHashMap<>();

    public FeignStatisticsCollector(MeterRegistry meterRegistry, String metricsPrefix, long slowCallThresholdMs) {
        this(meterRegistry, metricsPrefix, slowCallThresholdMs, "unknown");
    }

    public FeignStatisticsCollector(MeterRegistry meterRegistry, String metricsPrefix, long slowCallThresholdMs, String callerServiceName) {
        this.meterRegistry = meterRegistry;
        this.metricsPrefix = metricsPrefix;
        this.slowCallThresholdMs = slowCallThresholdMs;
        this.callerServiceName = callerServiceName != null ? callerServiceName : "unknown";
    }

    /**
     * 记录请求开始
     * 【请求计数】在 FeignRequestInterceptor 中调用
     *
     * 用途：
     * 1. 统计总请求数（包括成功和失败）
     * 2. 计算并发数（通过 Gauge 监控）
     * 3. 初始化内存统计（ServiceStatistics）
     */
    public void recordRequestStart(String serviceName, String method, String uri) {
        if (meterRegistry == null) {
            return;
        }
        // 更新内存统计（总请求数 +1）
        getOrCreateServiceStats(serviceName).recordRequestStart();

        // 记录请求计数到 Micrometer
        Counter.builder(metricsPrefix + ".requests")
                .tags(Tags.of(
                        "service", serviceName,
                        "method", method,
                        "uri", normalizeUri(uri),
                        "status", "pending" // 初始状态：pending → success/failure（后续更新）
                ))
                .description("Feign请求总数")
                .register(meterRegistry)
                .increment();
    }

    /**
     * 记录请求成功
     * 【指标收集核心方法】在 FeignResponseInterceptor 中调用（调用成功时）
     *
     * 收集的指标：
     * 1. feign.client.duration (Timer): 请求耗时分布（可算 P50/P95/P99）
     * 2. feign.client.success (Counter): 成功请求数
     * 3. feign.client.slow_calls (Counter): 慢调用数（超过 slowCallThresholdMs）
     *
     * 标签维度：service / method / uri / status
     * URI 规范化：/api/users/123 → /api/users/{id}（防止指标爆炸）
     *
     * 慢调用检测：超过 slowCallThresholdMs 的调用会触发慢调用告警
     */
    public void recordSuccess(String serviceName, String method, String uri, long durationMs) {
        ServiceStatistics stats = getOrCreateServiceStats(serviceName);
        stats.recordSuccess(durationMs);

        if (meterRegistry != null) {
            // 慢调用检测：超过阈值时记录 WARN 日志
            if (durationMs > slowCallThresholdMs) {
                log.warn("[feign][stats] 慢调用 | caller={} service={} method={} uri={} duration={}ms threshold={}ms",
                        callerServiceName, serviceName, method, uri, durationMs, slowCallThresholdMs);
            }
        }

        // 构建标签：service/method/uri/status（用于 Prometheus 查询和 Grafana 面板）
        Tags tags = Tags.of(
                "service", serviceName,
                "method", method,
                "uri", normalizeUri(uri),
                "status", "success"
        );

        // 记录请求耗时分布（Timer 类型，支持百分位统计）
        Timer.builder(metricsPrefix + ".duration")
                .tags(tags)
                .description("Feign请求耗时(ms)")
                .register(meterRegistry)
                .record(durationMs, java.util.concurrent.TimeUnit.MILLISECONDS);

        // 记录成功计数（Counter 类型，支持速率计算）
        Counter.builder(metricsPrefix + ".success")
                .tags(tags)
                .description("Feign请求成功数")
                .register(meterRegistry)
                .increment();

        // 慢调用检测：超过阈值时记录慢调用指标（可触发 Grafana 告警）
        if (durationMs > slowCallThresholdMs) {
            stats.recordSlowCall();
            Counter.builder(metricsPrefix + ".slow_calls")
                    .tags(tags)
                    .description("Feign慢调用数")
                    .register(meterRegistry)
                    .increment();
        }
    }

    /**
     * 记录请求失败
     * 【失败指标收集】额外记录异常类型作为指标标签
     *
     * 额外标签：
     * - exception: 异常类型（如 IOException、SocketTimeoutException）
     *   便于按异常维度排查问题（如 "哪些服务超时最多？"）
     *
     * 注意：即使统计记录失败，也不会影响正常调用流程
     */
    public void recordFailure(String serviceName, String method, String uri, long durationMs, Throwable error) {
        ServiceStatistics stats = getOrCreateServiceStats(serviceName);
        stats.recordFailure(durationMs);

        if (meterRegistry != null) {
            log.error("[feign][stats] 请求失败 | caller={} service={} method={} uri={} duration={}ms",
                    callerServiceName, serviceName, method, uri, durationMs, error);
            return;
        }

        // 构建标签：增加 exception 维度（用于按异常类型分析失败原因）
        Tags tags = Tags.of(
                "service", serviceName,
                "method", method,
                "uri", normalizeUri(uri),
                "status", "failure",
                "exception", error.getClass().getSimpleName()  // 异常类型（如 IOException）
        );

        // 记录失败请求的耗时分布（支持按异常类型分析耗时）
        Timer.builder(metricsPrefix + ".duration")
                .tags(tags)
                .description("Feign请求耗时(ms)")
                .register(meterRegistry)
                .record(durationMs, java.util.concurrent.TimeUnit.MILLISECONDS);

        // 记录失败计数（支持速率计算和告警规则）
        Counter.builder(metricsPrefix + ".failure")
                .tags(tags)
                .description("Feign请求失败数")
                .register(meterRegistry)
                .increment();
    }

    /**
     * 记录熔断降级
     * 【降级指标收集】记录触发降级的次数和原因
     *
     * 标签维度：
     * - service: 目标服务名
     * - method:  HTTP 方法
     * - uri:     请求路径
     * - reason:  降级原因（如异常类型、熔断器状态）
     *
     * 使用场景：
     * - 监控面板：实时显示降级次数和趋势
     * - 告警规则：降级次数超过阈值触发告警
     * - 故障定位：按降级原因分组统计，快速定位问题
     */
    public void recordFallback(String serviceName, String method, String uri, String reason) {
        if (meterRegistry == null) {
            return;
        }
        // 更新内存统计（用于 Actuator Endpoint 展示）
        getOrCreateServiceStats(serviceName).recordFallback();

        // 记录降级计数到 Micrometer（支持 Prometheus 查询）
        Counter.builder(metricsPrefix + ".fallback")
                .tags(Tags.of(
                        "service", serviceName,
                        "method", method,
                        "uri", normalizeUri(uri),
                        "reason", reason  // 降级原因（如 IOException、CircuitBreakerOpen）
                ))
                .description("Feign降级触发数")
                .register(meterRegistry)
                .increment();

        log.warn("[feign][stats] 触发降级 | caller={} service={} method={} uri={} reason={}",
                callerServiceName, serviceName, method, uri, reason);
    }

    /**
     * 记录重试
     * 【重试指标收集】记录重试次数和当前重试尝试数
     *
     * 标签维度：
     * - service: 目标服务名
     * - method:  HTTP 方法
     * - uri:     请求路径
     * - attempt: 当前重试尝试数（1/2/3...）
     *
     * 使用场景：
     * - 监控面板：实时显示重试次数和趋势
     * - 告警规则：重试次数超过阈值触发告警（可能表示下游服务不稳定）
     * - 故障定位：按重试次数分析服务稳定性
     */
    public void recordRetry(String serviceName, String method, String uri, int attempt) {
        if (meterRegistry == null) {
            return;
        }
        // 更新内存统计
        getOrCreateServiceStats(serviceName).recordRetry();

        // 记录重试计数到 Micrometer
        Counter.builder(metricsPrefix + ".retry")
                .tags(Tags.of(
                        "service", serviceName,
                        "method", method,
                        "uri", normalizeUri(uri),
                        "attempt", String.valueOf(attempt)  // 重试尝试数（1/2/3...）
                ))
                .description("Feign重试次数")
                .register(meterRegistry)
                .increment();

        log.info("[feign][stats] 重试 | caller={} service={} method={} uri={} attempt={}",
                callerServiceName, serviceName, method, uri, attempt);
    }

    /**
     * 获取服务统计数据
     * 用于 Actuator Endpoint 展示
     */
    public ServiceStatistics getServiceStatistics(String serviceName) {
        return serviceStatistics.get(serviceName);
    }

    /**
     * 获取所有服务统计数据的不可变副本
     * 【线程安全】返回不可变 Map，防止并发修改
     */
    public Map<String, ServiceStatistics> getAllStatistics() {
        return Map.copyOf(serviceStatistics);
    }

    /**
     * 重置指定服务的统计数据
     * 【运维 API】通过 Actuator Endpoint 触发
     *
     * 使用场景：
     * - 统计数据异常：需要清空历史数据重新开始统计
     * - 故障恢复：重置后重新观察服务状态
     *
     * 注意：重置后历史数据丢失，无法恢复
     */
    public void reset(String serviceName) {
        ServiceStatistics stats = serviceStatistics.get(serviceName);
        if (stats != null) {
            stats.reset();
        }
    }

    /**
     * 重置所有统计
     * 【批量重置】清空所有服务的统计数据
     */
    public void resetAll() {
        serviceStatistics.values().forEach(ServiceStatistics::reset);
    }

    /**
     * 获取或创建服务统计实例
     * 【线程安全】使用 ConcurrentHashMap.computeIfAbsent 保证原子性
     */
    private ServiceStatistics getOrCreateServiceStats(String serviceName) {
        return serviceStatistics.computeIfAbsent(serviceName, k -> new ServiceStatistics(serviceName));
    }

    /**
     * 规范化 URI，避免细粒度指标爆炸
     * 【指标安全策略】将路径中的动态参数替换为占位符
     *
     * 问题：如果 URI 包含动态 ID（如 /api/users/123），
     * 每个不同的 ID 都会产生一个独立的指标，导致：
     * - Prometheus 存储爆炸
     * - Grafana 面板无法聚合
     *
     * 解决：将数字 ID 替换为 {id}，使指标可聚合
     * 示例：
     *   /api/users/123/orders/456?page=1 → /api/users/{id}/orders/{id}
     *   /api/products/SKU001 → /api/products/SKU001（非数字不替换）
     */
    private String normalizeUri(String uri) {
        if (uri == null) {
            return "unknown";
        }
        // 移除查询参数（? 后面的部分）
        int queryIndex = uri.indexOf('?');
        if (queryIndex > 0) {
            uri = uri.substring(0, queryIndex);
        }
        // 替换路径参数（简单处理：将连续数字替换为 {id}）
        // 正则 /\\d+ 匹配一个或多个数字
        return uri.replaceAll("/\\d+", "/{id}");
    }

    /**
     * 服务统计信息内部类
     * 【内存统计数据】按服务名分组，用于 Actuator Endpoint 展示
     *
     * 与 Micrometer 指标的区别：
     * - Micrometer: 面向 Prometheus/Grafana，支持时间序列查询
     * - ServiceStatistics: 面向运维 API，提供实时聚合数据
     *
     * 线程安全：使用 AtomicLong + synchronized 保证并发安全
     * 重置机制：支持 reset() 清空统计（通过 Actuator Endpoint 触发）
     */
    public static class ServiceStatistics {
        private final String serviceName;
        // 使用 AtomicLong 保证原子性（支持高并发场景）
        private final AtomicLong totalRequests = new AtomicLong(0);
        private final AtomicLong successCount = new AtomicLong(0);
        private final AtomicLong failureCount = new AtomicLong(0);
        private final AtomicLong slowCallCount = new AtomicLong(0);
        private final AtomicLong fallbackCount = new AtomicLong(0);
        private final AtomicLong retryCount = new AtomicLong(0);
        private final AtomicLong totalDurationMs = new AtomicLong(0);
        // min/max 使用 volatile 保证可见性（非原子操作，需要 synchronized 保护）
        private volatile long minDurationMs = Long.MAX_VALUE;
        private volatile long maxDurationMs = 0;

        public ServiceStatistics(String serviceName) {
            this.serviceName = serviceName;
        }

        void recordRequestStart() {
            // 总请求数 +1（原子操作）
            totalRequests.incrementAndGet();
        }

        void recordSuccess(long durationMs) {
            successCount.incrementAndGet();
            recordDuration(durationMs);
        }

        void recordFailure(long durationMs) {
            failureCount.incrementAndGet();
            recordDuration(durationMs);
        }

        void recordSlowCall() {
            slowCallCount.incrementAndGet();
        }

        void recordFallback() {
            fallbackCount.incrementAndGet();
        }

        void recordRetry() {
            retryCount.incrementAndGet();
        }

        /**
         * 记录请求耗时（线程安全）
         * 使用 synchronized 保护 min/max 更新（非原子操作）
         * AtomicLong.addAndGet 保证总耗时累加的原子性
         */
    /**
     * 记录请求耗时（线程安全）
     * 【原子操作】使用 synchronized 保护 min/max 更新
     *
     * 为什么需要 synchronized：
     * - AtomicLong.addAndGet 是原子的（总耗时累加）
     * - Math.min/max 不是原子的（需要 synchronized 保护）
     * - synchronized 保证 min/max 更新的原子性
     */
    private synchronized void recordDuration(long durationMs) {
        totalDurationMs.addAndGet(durationMs);
        minDurationMs = Math.min(minDurationMs, durationMs);
        maxDurationMs = Math.max(maxDurationMs, durationMs);
    }

    /**
     * 重置所有统计数据
     * 【运维 API】通过 Actuator Endpoint 触发
     *
     * 重置后：
     * - 所有计数器归零
     * - minDurationMs 恢复为 Long.MAX_VALUE（未记录状态）
     * - maxDurationMs 恢复为 0
     */
    void reset() {
        totalRequests.set(0);
        successCount.set(0);
        failureCount.set(0);
        slowCallCount.set(0);
        fallbackCount.set(0);
        retryCount.set(0);
        totalDurationMs.set(0);
        minDurationMs = Long.MAX_VALUE;
        maxDurationMs = 0;
    }

        public String getServiceName() {
            return serviceName;
        }

        public long getTotalRequests() {
            return totalRequests.get();
        }

        public long getSuccessCount() {
            return successCount.get();
        }

        public long getFailureCount() {
            return failureCount.get();
        }

        public long getSlowCallCount() {
            return slowCallCount.get();
        }

        public long getFallbackCount() {
            return fallbackCount.get();
        }

        public long getRetryCount() {
            return retryCount.get();
        }

        /**
         * 获取成功率百分比
         * 成功率 = 成功数 / (成功数 + 失败数) * 100
         * 无除零保护：当成功数和失败数都为 0 时返回 100.0%（假设成功）
         */
        public double getSuccessRate() {
            long total = successCount.get() + failureCount.get();
            return total == 0 ? 100.0 : (successCount.get() * 100.0 / total);
        }

        /**
         * 获取平均耗时（毫秒）
         * 平均耗时 = 总耗时 / (成功数 + 失败数)
         * 无除零保护：当无调用时返回 0
         */
        public long getAvgDurationMs() {
            long count = successCount.get() + failureCount.get();
            return count == 0 ? 0 : totalDurationMs.get() / count;
        }

        /**
         * 获取最小耗时（毫秒）
         * 无调用时返回 0（Long.MAX_VALUE 是初始值，表示未记录）
         */
        public long getMinDurationMs() {
            return minDurationMs == Long.MAX_VALUE ? 0 : minDurationMs;
        }

        public long getMaxDurationMs() {
            return maxDurationMs;
        }

        @Override
        public String toString() {
            return String.format(
                    "ServiceStatistics{service='%s', requests=%d, success=%d, failure=%d, " +
                            "slowCalls=%d, fallbacks=%d, retries=%d, successRate=%.2f%%, " +
                            "avgDuration=%dms, minDuration=%dms, maxDuration=%dms}",
                    serviceName,
                    getTotalRequests(), getSuccessCount(), getFailureCount(),
                    getSlowCallCount(), getFallbackCount(), getRetryCount(), getSuccessRate(),
                    getAvgDurationMs(), getMinDurationMs(), getMaxDurationMs()
            );
        }
    }
}
