package com.instancescale.feign.config;

import feign.Logger;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Feign 配置日志输出器
 * ============================================================
 * 在应用启动后打印当前生效的 Feign 增强配置信息，
 * 便于运维人员快速确认重试、熔断、统计、OkHttp 等参数。
 *
 * 调用时机：
 * 通过 FeignEnhanceAutoConfiguration 中注册的 SmartInitializingSingleton
 * 在所有单例 Bean 初始化完成后触发，确保配置已绑定完毕。
 *
 * 输出内容（4 大配置模块）：
 * - retry 配置：maxAttempts、initialBackoff、maxBackoff、multiplier
 * - circuit-breaker 配置：slidingWindow、failureRateThreshold、waitDuration
 * - statistics 配置：metricsPrefix、slowCallThreshold
 * - okhttp 配置：connectTimeout、readTimeout、writeTimeout、connectionPool
 * - 按服务覆盖配置（如有）
 *
 * 用途：
 * - 应用启动时快速确认配置是否生效
 * - 运维排查问题时一目了然当前参数
 * - 配置变更后重启时对比新旧配置
 */
@Slf4j
final class FeignConfigLogger {
    private FeignConfigLogger() {
    }

    /**
     * 打印当前生效的完整配置
     * 使用 INFO 级别输出，应用启动时可见。
     * 输出格式：[feign] 模块已装配 | application=xxx instancescale.feign.enabled=true
     *
     * @param properties    配置属性对象（绑定 instancescale.feign.* 前缀）
     * @param applicationName 应用名称（spring.application.name）
     */
    static void logEffectiveConfig(FeignEnhanceProperties properties, String applicationName) {
        FeignEnhanceProperties.RetryConfig retry = properties.getRetry();
        FeignEnhanceProperties.CircuitBreakerConfig cb = properties.getCircuitBreaker();
        FeignEnhanceProperties.StatisticsConfig stats = properties.getStatistics();
        FeignEnhanceProperties.OkHttpConfig okhttp = properties.getOkhttp();
        log.info("[feign] 模块已装配 | application={} instancescale.feign.enabled={}", applicationName, properties.isEnabled());
        log.info(
                "[feign] retry 配置 | enabled={} maxAttempts={} initialBackoff={}ms maxBackoff={}ms multiplier={}",
                retry.isEnabled(),
                retry.getMaxAttempts(),
                retry.getInitialBackoff().toMillis(),
                retry.getMaxBackoff().toMillis(),
                retry.getMultiplier());
        log.info(
                "[feign] circuit-breaker 配置 | enabled={} slidingWindowType={} slidingWindowSize={} " +
                        "minimumNumberOfCalls={} failureRateThreshold={}% waitDurationInOpenState={}s slowCallDurationThreshold={}ms",
                cb.isEnabled(),
                cb.getSlidingWindowType(),
                cb.getSlidingWindowSize(),
                cb.getMinimumNumberOfCalls(),
                cb.getFailureRateThreshold(),
                cb.getWaitDurationInOpenState().toSeconds(),
                cb.getSlowCallDurationThreshold().toMillis());
        log.info(
                "[feign] statistics 配置 | enabled={} metricsPrefix={} slowCallThreshold={}ms recordRequestDetails={}",
                stats.isEnabled(),
                stats.getMetricsPrefix(),
                stats.getSlowCallThreshold().toMillis(),
                stats.isRecordRequestDetails());
        log.info(
                "[feign] okhttp 配置 | enabled={} connectTimeout={}s readTimeout={}s writeTimeout={}s maxIdleConnections={} keepAliveDuration={}min",
                okhttp.isEnabled(),
                okhttp.getConnectTimeout().toSeconds(),
                okhttp.getReadTimeout().toSeconds(),
                okhttp.getWriteTimeout().toSeconds(),
                okhttp.getMaxIdleConnections(),
                okhttp.getKeepAliveDuration().toMinutes());
        if (!properties.getServices().isEmpty()) {
            log.info("[feign] 按服务覆盖配置 | serviceCount={} names={}", properties.getServices().size(), properties.getServices().keySet());
        }
    }
}