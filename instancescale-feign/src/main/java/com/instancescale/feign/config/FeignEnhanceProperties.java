package com.instancescale.feign.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Feign 增强配置属性类
 * ============================================================
 * 绑定 application.yml 中 instancescale.feign.* 前缀的所有配置项。
 * 支持按服务名隔离配置（通过 services Map）。
 *
 * 配置结构：
 * instancescale:
 *   feign:
 *     enabled: true
 *     retry:
 *       enabled: true
 *       max-attempts: 3
 *       initial-backoff: 100ms
 *     circuit-breaker:
 *       enabled: true
 *       sliding-window-type: COUNT_BASED
 *       failure-rate-threshold: 50.0
 *     statistics:
 *       enabled: true
 *       metrics-prefix: feign.client
 *     okhttp:
 *       enabled: true
 *       connect-timeout: 10s
 *     services:
 *       order-service:
 *         circuit-breaker-enabled: true
 *         timeout: 5000ms
 *
 * @author chenhuaijie
 */
@Data
@ConfigurationProperties(prefix = "instancescale.feign")
public class FeignEnhanceProperties {

    /** 模块总开关，false 时不加载任何 Feign 增强 Bean */
    private boolean enabled = true;

    /** 重试配置 */
    private RetryConfig retry = new RetryConfig();

    /** 熔断器配置（基于 Resilience4j） */
    private CircuitBreakerConfig circuitBreaker = new CircuitBreakerConfig();

    /** 统计配置（Micrometer 指标） */
    private StatisticsConfig statistics = new StatisticsConfig();

    /** OkHttp 客户端配置 */
    private OkHttpConfig okhttp = new OkHttpConfig();

    /**
     * 全局空值兜底降级。默认关闭：远程失败应抛错，由调用方显式配置 fallback。
     * 开启后未配置 fallback 的 Client 会在失败时返回 null / 0 / false。
     */
    private NullFallbackConfig nullFallback = new NullFallbackConfig();

    /**
     * 按服务名称隔离的配置
     * key: 服务名（与 @FeignClient 的 name 一致）
     * value: 该服务特定的配置（覆盖全局配置）
     */
    private Map<String, ServiceConfig> services = new LinkedHashMap<>();

    @Data
    public static class NullFallbackConfig {
        /** 是否为未配置 fallback 的 Feign Client 注入 TypedNullFallbackFactory */
        private boolean enabled = false;
    }

    /**
     * 重试配置子类
     * 【指数退避重试策略】
     *
     * 指数退避公式：backoff = initialBackoff * multiplier^n
     * 示例（默认配置）：
     *   maxAttempts=3, initialBackoff=100ms, multiplier=2.0
     *   第1次重试：等待 ~75~125ms（100ms * 0.75~1.25）
     *   第2次重试：等待 ~150~250ms（200ms * 0.75~1.25）
     *   第3次重试：达到最大重试次数，抛出异常
     *
     * 关键参数：
     * - maxAttempts: 最大重试次数（包含首次调用）
     * - initialBackoff: 初始退避时间（首次重试的等待时间）
     * - maxBackoff: 最大退避上限（防止指数增长导致过长等待）
     * - multiplier: 退避乘数（通常设为 2.0，即每次翻倍）
     */
    @Data
    public static class RetryConfig {
        /** 是否启用重试（全局开关） */
        private boolean enabled = true;

        /** 最大重试次数（包含首次调用，即总共尝试次数 = maxAttempts） */
        private int maxAttempts = 3;

        /** 初始退避时间（首次重试的等待时间） */
        private Duration initialBackoff = Duration.ofMillis(100);

        /** 最大退避时间上限（防止指数增长导致过长等待） */
        private Duration maxBackoff = Duration.ofSeconds(1);

        /** 退避时间乘数（通常设为 2.0，即每次翻倍） */
        private double multiplier = 2.0;
    }

    /**
     * 熔断器配置子类
     * 【Resilience4j CircuitBreaker 配置】
     *
     * 熔断器状态机：
     * CLOSED → OPEN → HALF_OPEN → CLOSED（恢复）
     *            ↑         ↓
     *            └─────────┘（失败继续熔断）
     *
     * 关键参数详解：
     * - slidingWindowType: 滑动窗口类型
     *   - COUNT_BASED: 按调用次数统计（如最近 100 次调用的失败率）
     *   - TIME_BASED:  按时间窗口统计（如最近 60 秒内的失败率）
     * - slidingWindowSize: 滑动窗口大小（决定统计范围）
     * - minimumNumberOfCalls: 触发熔断的最小调用数（防止小样本误判）
     * - failureRateThreshold: 失败率阈值（%），超过此值 CLOSED→OPEN
     * - slowCallRateThreshold: 慢调用率阈值（%），超过此值也可触发熔断
     * - slowCallDurationThreshold: 慢调用判定阈值（超过此耗时计为慢调用）
     * - waitDurationInOpenState: OPEN 状态等待时间（超时后进入 HALF_OPEN）
     * - permittedNumberOfCallsInHalfOpenState: 半开状态允许的调用数（探测窗口）
     * - automaticTransitionFromOpenToHalfOpenEnabled: 是否自动从 OPEN 转 HALF_OPEN
     */
    @Data
    public static class CircuitBreakerConfig {
        /** 是否启用熔断器（全局开关） */
        private boolean enabled = true;

        /** 滑动窗口类型：COUNT_BASED（按调用次数）或 TIME_BASED（按时间） */
        private String slidingWindowType = "COUNT_BASED";

        /** 滑动窗口大小（COUNT_BASED 时为调用次数，TIME_BASED 时为秒数） */
        private int slidingWindowSize = 100;

        /** 触发熔断的最小调用次数（窗口内至少达到此数量才计算失败率） */
        private int minimumNumberOfCalls = 10;

        /** 失败率阈值（百分比），超过此值熔断器状态从 CLOSED 转为 OPEN */
        private float failureRateThreshold = 50.0f;

        /** 慢调用率阈值（百分比），超过此值也会触发熔断 */
        private float slowCallRateThreshold = 100.0f;

        /** 慢调用判定阈值（超过此耗时的调用计为慢调用） */
        private Duration slowCallDurationThreshold = Duration.ofSeconds(2);

        /** 半开状态下允许通过的调用次数（用于探测服务恢复） */
        private int permittedNumberOfCallsInHalfOpenState = 10;

        /** 熔断后等待进入半开状态的时间 */
        private Duration waitDurationInOpenState = Duration.ofSeconds(5);

        /** 是否自动从 OPEN 状态转换到 HALF_OPEN 状态 */
        private boolean automaticTransitionFromOpenToHalfOpenEnabled = true;
    }

    /**
     * 统计配置子类
     * 【Micrometer 指标配置】控制 Feign 调用指标的采集行为
     *
     * 关键参数：
     * - metricsPrefix: 指标名称前缀（如 feign.client → feign.client.requests）
     * - slowCallThreshold: 慢调用判定阈值（超过此耗时的调用会触发慢调用告警）
     * - recordRequestDetails: 是否记录请求详情（Header/Param 等）
     *   - false: 生产环境推荐，避免日志过大
     *   - true:  调试环境使用，记录完整请求信息
     */
    @Data
    public static class StatisticsConfig {
        /** 是否启用统计（全局开关） */
        private boolean enabled = true;

        /** Micrometer 指标前缀（如 feign.client → feign.client.requests） */
        private String metricsPrefix = "feign.client";

        /** 慢调用判定阈值（超过此耗时的调用会触发慢调用告警） */
        private Duration slowCallThreshold = Duration.ofSeconds(1);

        /** 是否记录请求详情（Header/Param 等，生产环境慎用，会产生大量日志） */
        private boolean recordRequestDetails = false;
    }

    /**
     * OkHttp 客户端配置子类
     * 替代 Feign 默认的 HttpURLConnection，提供连接池和更灵活的超时控制。
     */
    @Data
    public static class OkHttpConfig {
        /** 是否启用 OkHttp */
        private boolean enabled = true;

        /** 连接超时时间（建立 TCP 连接的最大等待时间） */
        private Duration connectTimeout = Duration.ofSeconds(10);

        /** 读取超时时间（等待服务端响应的最大时间） */
        private Duration readTimeout = Duration.ofSeconds(60);

        /** 写入超时时间（发送请求体的最大时间） */
        private Duration writeTimeout = Duration.ofSeconds(60);

        /** 最大空闲连接数（连接池中保留的空闲连接上限） */
        private int maxIdleConnections = 200;

        /** 连接保活时长（空闲连接的最大存活时间） */
        private Duration keepAliveDuration = Duration.ofMinutes(5);

        /** 是否开启连接池 */
        private boolean connectionPoolEnabled = true;

        /** 连接失败时是否自动重试 */
        private boolean retryOnConnectionFailure = true;
    }

    /**
     * 按服务隔离的配置子类
     * 【服务级配置覆盖】针对特定服务定制熔断/超时/慢调用参数
     *
     * 使用场景：
     * - 核心服务：降低熔断阈值（如 failureRateThreshold=80%），避免误熔断
     * - 非核心服务：提高熔断阈值（如 failureRateThreshold=30%），快速失败
     * - 高延迟服务：调整慢调用阈值（如 slowCallThreshold=5s）
     *
     * 配置示例：
     * instancescale.feign.services:
     *   order-service:
     *     circuit-breaker-enabled: true
     *     timeout: 5000ms
     *     slow-call-threshold: 3000ms
     */
    @Data
    public static class ServiceConfig {
        /** 是否对该服务启用熔断。false 时该服务调用不经过熔断器；未配置时跟随全局开关。 */
        private Boolean circuitBreakerEnabled;

        /** 该服务特定的超时时间（覆盖 OkHttp 全局超时） */
        private Duration timeout;

        /** 该服务特定的慢调用阈值（覆盖全局 slowCallThreshold） */
        private Duration slowCallThreshold;
    }
}