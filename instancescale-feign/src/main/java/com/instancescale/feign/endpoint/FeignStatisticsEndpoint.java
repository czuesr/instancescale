package com.instancescale.feign.endpoint;

import com.instancescale.feign.statistics.FeignStatisticsCollector;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import jakarta.annotation.Resource;
import lombok.Data;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.boot.actuate.endpoint.annotation.Selector;
import org.springframework.boot.actuate.endpoint.annotation.WriteOperation;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;


/**
 * Feign 统计信息 Actuator Endpoint
 * ============================================================
 * 暴露 /actuator/feignstats 端点，提供 Feign 调用的运维 API：
 *
 * GET  /feignstats                    → 获取所有 Feign 统计信息
 * GET  /feignstats/{serviceName}      → 获取指定服务的统计信息
 * POST /feignstats/{serviceName}      → 重置指定服务的统计和熔断器（需 unrestricted）
 *
 * 数据来源：
 * 1. FeignStatisticsCollector: 内存统计数据（服务维度）
 * 2. CircuitBreakerRegistry: 熔断器状态和指标
 *
 * 使用场景：
 * - 运维排查：快速查看某服务的调用成功率、耗时分布、降级次数
 * - 监控告警：通过 Prometheus 抓取端点数据，Grafana 可视化
 * - 运维干预：重置统计或熔断器状态
 */
@Endpoint(id = "feignstats")
@ConditionalOnClass(name = "org.springframework.boot.actuate.endpoint.annotation.Endpoint")
public class FeignStatisticsEndpoint {

    @Autowired(required = false)
    private FeignStatisticsCollector statisticsCollector;

    @Autowired(required = false)
    private CircuitBreakerRegistry circuitBreakerRegistry;

    /**
     * 获取所有 Feign 统计信息
     */
    @ReadOperation
    public FeignStatsResponse getAllStats() {
        FeignStatsResponse response = new FeignStatsResponse();

        // 服务调用统计
        if (statisticsCollector != null) {
            response.setServiceStats(
                    statisticsCollector.getAllStatistics().entrySet().stream()
                            .collect(Collectors.toMap(
                                    Map.Entry::getKey,
                                    e -> toServiceStatsDto(e.getValue())
                            ))
            );
        }

        // 熔断器状态
        if (circuitBreakerRegistry != null) {
            response.setCircuitBreakers(
                    circuitBreakerRegistry.getAllCircuitBreakers().stream()
                            .map(this::toCircuitBreakerDto)
                            .collect(Collectors.toList())
            );
        }

        return response;
    }

    /**
     * 获取指定服务的统计信息
     */
    @ReadOperation
    public ServiceStatsDto getServiceStats(@Selector String serviceName) {
        if (statisticsCollector == null) {
            return null;
        }
        var stats = statisticsCollector.getServiceStatistics(serviceName);
        return stats != null ? toServiceStatsDto(stats) : null;
    }

    /**
     * 重置指定服务的统计和熔断器
     * 【运维干预 API】通过 POST /actuator/feignstats/{serviceName} 调用
     *
     * 使用场景：
     * - 熔断器误判：下游服务已恢复，但熔断器仍在 OPEN 状态
     * - 统计数据异常：需要清空历史数据重新开始统计
     * - 故障恢复：手动重置后重新观察服务状态
     *
     * 注意：如果底层问题未解决，重置后会很快再次熔断
     */
    @WriteOperation
    public Map<String, String> resetStats(@Selector String serviceName) {
        Map<String, String> result = new HashMap<>();
        // 重置内存统计数据
        if (statisticsCollector != null) {
            statisticsCollector.reset(serviceName);
            result.put("statistics", "reset");
        }
        // 重置熔断器状态（从 OPEN 强制转为 CLOSED）
        if (circuitBreakerRegistry != null) {
            try {
                circuitBreakerRegistry.circuitBreaker(serviceName).reset();
                result.put("circuitBreaker", "reset");
            } catch (Exception e) {
                // 熔断器不存在时返回 not found（不影响整体响应）
                result.put("circuitBreaker", "not found");
            }
        }
        result.put("service", serviceName);
        result.put("status", "success");
        return result;
    }

    private ServiceStatsDto toServiceStatsDto(FeignStatisticsCollector.ServiceStatistics stats) {
        ServiceStatsDto dto = new ServiceStatsDto();
        dto.setServiceName(stats.getServiceName());
        dto.setTotalRequests(stats.getTotalRequests());
        dto.setSuccessCount(stats.getSuccessCount());
        dto.setFailureCount(stats.getFailureCount());
        dto.setSlowCallCount(stats.getSlowCallCount());
        dto.setFallbackCount(stats.getFallbackCount());
        dto.setRetryCount(stats.getRetryCount());
        dto.setSuccessRate(String.format("%.2f%%", stats.getSuccessRate()));
        dto.setAvgDurationMs(stats.getAvgDurationMs());
        dto.setMinDurationMs(stats.getMinDurationMs());
        dto.setMaxDurationMs(stats.getMaxDurationMs());
        return dto;
    }

    private CircuitBreakerDto toCircuitBreakerDto(CircuitBreaker cb) {
        CircuitBreakerDto dto = new CircuitBreakerDto();
        dto.setName(cb.getName());
        dto.setState(cb.getState().name());
        CircuitBreaker.Metrics metrics = cb.getMetrics();
        dto.setSuccessfulCalls(metrics.getNumberOfSuccessfulCalls());
        dto.setFailedCalls(metrics.getNumberOfFailedCalls());
        dto.setFailureRate(String.format("%.2f%%", metrics.getFailureRate()));
        dto.setSlowCallRate(String.format("%.2f%%", metrics.getSlowCallRate()));
        dto.setNotPermittedCalls(metrics.getNumberOfNotPermittedCalls());
        dto.setBufferedCalls(metrics.getNumberOfBufferedCalls());
        return dto;
    }

    // ========== 内部 DTO 类 ==========
    @Data
    public static class FeignStatsResponse {
        private Map<String, ServiceStatsDto> serviceStats = new HashMap<>();
        private List<CircuitBreakerDto> circuitBreakers;
    }

    @Data
    public static class ServiceStatsDto {
        private String serviceName;
        private long totalRequests;
        private long successCount;
        private long failureCount;
        private long slowCallCount;
        private long fallbackCount;
        private long retryCount;
        private String successRate;
        private long avgDurationMs;
        private long minDurationMs;
        private long maxDurationMs;
    }

    @Data
    public static class CircuitBreakerDto {
        private String name;
        private String state;
        private int successfulCalls;
        private int failedCalls;
        private String failureRate;
        private String slowCallRate;
        private long notPermittedCalls;
        private int bufferedCalls;
    }
}
