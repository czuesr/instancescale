package com.instancescale.feign.config;

import com.instancescale.feign.circuitbreaker.CircuitBreakerCapability;
import com.instancescale.feign.circuitbreaker.CircuitBreakerFeignClient;
import com.instancescale.feign.circuitbreaker.CircuitBreakerStateChangeListener;
import com.instancescale.feign.endpoint.FeignStatisticsEndpoint;
import com.instancescale.feign.fallback.TypedNullFallbackFactory;
import com.instancescale.feign.interceptor.FeignRequestInterceptor;
import com.instancescale.feign.interceptor.FeignResponseInterceptor;
import com.instancescale.feign.retry.EnhancedRetryer;
import com.instancescale.feign.statistics.FeignStatisticsCollector;
import feign.Capability;
import feign.Logger;
import feign.RequestInterceptor;
import feign.Retryer;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Feign 增强模块自动配置类
 * ============================================================
 * Spring Boot 自动装配入口，根据 classpath 和配置条件装配所有 Feign 增强组件。
 *
 * 装配的组件清单：
 * ┌──────────────────────────────────────────────────────────┐
 * │  组件                        │  条件                      │
 * ├──────────────────────────────────────────────────────────┤
 * │  EnhancedRetryer             │  instancescale.feign.retry       │
 * │  CircuitBreakerRegistry      │  instancescale.feign.circuit-b.. │
 * │  TimeLimiterRegistry         │  instancescale.feign.circuit-b.. │
 * │  FeignStatisticsCollector    │  instancescale.feign.statistics  │
 * │  FeignRequestInterceptor     │  始终注册                   │
 * │  FeignResponseInterceptor    │  instancescale.feign.statistics  │
 * │  OkHttpClient                │  instancescale.feign.okhttp      │
 * │  Logger.Level                │  始终注册（BASIC 级别）     │
 * └──────────────────────────────────────────────────────────┘
 *
 * 组件装配顺序：
 * 1. 属性配置 → 2. 重试器 → 3. OkHttp → 4. 熔断器 → 5. 统计 → 6. 拦截器
 *
 * @author instancescale
 */
@AutoConfiguration
@ConditionalOnClass(feign.Feign.class)
@ConditionalOnProperty(prefix = "instancescale.feign", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(FeignEnhanceProperties.class)
@Import({FeignGlobalNullFallbackSpecificationConfiguration.class, FeignCircuitBreakerSpecificationConfiguration.class})
@Slf4j
public class FeignEnhanceAutoConfiguration {

    @Autowired
    private FeignEnhanceProperties feignEnhanceProperties;

    @Value("${spring.application.name:unknown}")
    private String applicationName;

    /**
     * 配置日志输出初始化器
     * 在所有单例 Bean 初始化完成后，打印当前生效的配置信息。
     * 便于运维排查问题，一目了然当前的重试/熔断/统计参数。
     */
    @Bean
    @ConditionalOnMissingBean(name = "feignConfigLogInitializer")
    public SmartInitializingSingleton feignConfigLogInitializer() {
        return () -> FeignConfigLogger.logEffectiveConfig(feignEnhanceProperties, applicationName);
    }

    /**
     * Feign 日志级别配置
     * BASIC 级别：记录请求方法、URL、响应状态码和执行时间。
     * 不记录请求头和请求体（避免日志过大）。
     */
    @Bean
    @ConditionalOnMissingBean
    public Logger.Level feignLoggerLevel() {
        return Logger.Level.BASIC;
    }

    /**
     * 注册增强型重试器（@Primary 优先使用）
     * 【重试配置核心】使用指数退避 + 随机抖动策略
     *
     * 与 Feign 默认重试器的区别：
     * - 默认: 线性退避（固定间隔），无最大退避限制
     * - 增强: 指数退避（间隔翻倍）+ 随机抖动（±25%）+ 最大退避上限
     *
     * 指数退避公式：backoff = initialBackoff * multiplier^attempt
     * 示例（默认配置 maxAttempts=3, initialBackoff=100ms, multiplier=2.0）：
     *   第1次重试：等待 ~75~125ms
     *   第2次重试：等待 ~150~250ms
     *   第3次重试：达到最大重试次数，抛出异常
     *
     * @Primary 标注：确保所有 Feign Client 默认使用此重试器
     * 参数来源：instancescale.feign.retry.* 配置项
     */
    @Bean
    @Primary
    @ConditionalOnProperty(prefix = "instancescale.feign.retry", name = "enabled", havingValue = "true", matchIfMissing = true)
    public Retryer enhancedRetryer() {
        FeignEnhanceProperties.RetryConfig retryConfig = feignEnhanceProperties.getRetry();
        log.info("[feign] 注册 EnhancedRetryer | maxAttempts={} initialBackoff={}ms maxBackoff={}ms multiplier={}",
                retryConfig.getMaxAttempts(),
                retryConfig.getInitialBackoff().toMillis(),
                retryConfig.getMaxBackoff().toMillis(),
                retryConfig.getMultiplier());

        // 创建增强型重试器：指数退避 + 随机抖动
        return new EnhancedRetryer(
                retryConfig.getMaxAttempts(),
                retryConfig.getInitialBackoff().toMillis(),
                retryConfig.getMaxBackoff().toMillis(),
                retryConfig.getMultiplier(),
                applicationName
        );
    }

    /**
     * OkHttp 客户端配置
     * 【HTTP 客户端优化】替代 Feign 默认的 HttpURLConnection
     *
     * 优势：
     * 1. 连接池复用：避免每次请求都建立新 TCP 连接
     * 2. 更灵活的超时配置：connectTimeout/readTimeout/writeTimeout
     * 3. 连接保活：keepAliveDuration 控制空闲连接存活时间
     * 4. 自动重试：retryOnConnectionFailure 控制连接失败时是否自动重试
     *
     * 参数来源：instancescale.feign.okhttp.* 配置项
     * - connectTimeout: TCP 连接建立超时（默认 10s）
     * - readTimeout:    等待服务端响应超时（默认 60s）
     * - writeTimeout:   发送请求体超时（默认 60s）
     */
    @Bean
    @ConditionalOnClass(OkHttpClient.class)
    @ConditionalOnProperty(prefix = "instancescale.feign.okhttp", name = "enabled", havingValue = "true", matchIfMissing = true)
    public OkHttpClient okHttpClient() {
        FeignEnhanceProperties.OkHttpConfig okHttpConfig = feignEnhanceProperties.getOkhttp();
        log.info("[feign] 注册 OkHttpClient | connectTimeout={}ms readTimeout={}ms writeTimeout={}ms",
                okHttpConfig.getConnectTimeout().toMillis(),
                okHttpConfig.getReadTimeout().toMillis(),
                okHttpConfig.getWriteTimeout().toMillis());

        return new OkHttpClient.Builder()
                .connectTimeout(okHttpConfig.getConnectTimeout().toMillis(), TimeUnit.MILLISECONDS)
                .readTimeout(okHttpConfig.getReadTimeout().toMillis(), TimeUnit.MILLISECONDS)
                .writeTimeout(okHttpConfig.getWriteTimeout().toMillis(), TimeUnit.MILLISECONDS)
                .build();
    }

    /**
     * Resilience4j 熔断器注册表
     * 【核心组件】管理所有 Feign 调用的 CircuitBreaker 实例
     *
     * 熔断器参数详解：
     * - slidingWindowType:       滑动窗口类型
     *   - COUNT_BASED: 按调用次数统计（如最近 100 次调用的失败率）
     *   - TIME_BASED:  按时间窗口统计（如最近 60 秒内的失败率）
     * - slidingWindowSize:       滑动窗口大小（决定统计范围）
     * - minimumNumberOfCalls:    触发熔断的最小调用数（防止小样本误判）
     * - failureRateThreshold:   失败率阈值（%），超过此值 CLOSED→OPEN
     * - slowCallDurationThreshold: 慢调用判定阈值（超过此耗时计为慢调用）
     * - slowCallRateThreshold:  慢调用率阈值（%），超过此值也可触发熔断
     * - waitDurationInOpenState: OPEN 状态等待时间（超时后进入 HALF_OPEN）
     * - permittedNumberOfCallsInHalfOpenState: 半开状态允许的调用数（探测窗口）
     *
     * 记录的异常类型（计入失败率）：
     * - IOException: 通用 IO 异常（网络问题）
     * - SocketTimeoutException: 套接字超时（网络延迟过高）
     * - FeignException: Feign 框架异常（HTTP 状态码错误、反序列化失败等）
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "instancescale.feign.circuit-breaker", name = "enabled", havingValue = "true", matchIfMissing = true)
    public CircuitBreakerRegistry circuitBreakerRegistry() {
        FeignEnhanceProperties.CircuitBreakerConfig cbConfig = feignEnhanceProperties.getCircuitBreaker();
        log.info("[feign] 注册 CircuitBreakerRegistry | failureRateThreshold={}% waitDurationInOpenState={}s",
                cbConfig.getFailureRateThreshold(),
                cbConfig.getWaitDurationInOpenState().toSeconds());

        // 滑动窗口类型解析：字符串配置 → 枚举值
        CircuitBreakerConfig.SlidingWindowType windowType =
                "TIME_BASED".equalsIgnoreCase(cbConfig.getSlidingWindowType())
                        ? CircuitBreakerConfig.SlidingWindowType.TIME_BASED
                        : CircuitBreakerConfig.SlidingWindowType.COUNT_BASED;

        // 构建熔断器默认配置
        CircuitBreakerConfig defaultConfig = CircuitBreakerConfig.custom()
                .slidingWindowType(windowType)
                .slidingWindowSize(cbConfig.getSlidingWindowSize())
                .minimumNumberOfCalls(cbConfig.getMinimumNumberOfCalls())
                .failureRateThreshold(cbConfig.getFailureRateThreshold())
                .slowCallDurationThreshold(cbConfig.getSlowCallDurationThreshold())
                .slowCallRateThreshold(cbConfig.getSlowCallRateThreshold())
                .waitDurationInOpenState(cbConfig.getWaitDurationInOpenState())
                .permittedNumberOfCallsInHalfOpenState(cbConfig.getPermittedNumberOfCallsInHalfOpenState())
                .automaticTransitionFromOpenToHalfOpenEnabled(cbConfig.isAutomaticTransitionFromOpenToHalfOpenEnabled())
                // 只有网络层和框架层异常才计入失败率，业务异常不触发熔断
                .recordExceptions(
                        java.io.IOException.class,
                        java.net.SocketTimeoutException.class,
                        feign.FeignException.class
                )
                .build();

        // 返回注册表：每个服务名对应一个独立的 CircuitBreaker 实例
        return CircuitBreakerRegistry.of(defaultConfig);
    }

    /**
     * 把熔断挂到 OpenFeign Client 构建路径。OPEN 时不再发起远程调用。
     */
    @Bean
    @ConditionalOnBean(CircuitBreakerRegistry.class)
    @ConditionalOnMissingBean(name = "instancescaleCircuitBreakerCapability")
    public Capability instancescaleCircuitBreakerCapability(CircuitBreakerRegistry circuitBreakerRegistry) {
        return new CircuitBreakerCapability(circuitBreakerRegistry, feignEnhanceProperties);
    }

    /**
     * 编程式熔断 API，供统计端点和运维调用。真正的 HTTP 调用走 {@link CircuitBreakerCapability}。
     */
    @Bean
    @ConditionalOnBean(CircuitBreakerRegistry.class)
    @ConditionalOnMissingBean
    public CircuitBreakerFeignClient circuitBreakerFeignClient(CircuitBreakerRegistry circuitBreakerRegistry) {
        return new CircuitBreakerFeignClient(circuitBreakerRegistry);
    }

    @Bean
    @ConditionalOnBean(CircuitBreakerRegistry.class)
    @ConditionalOnMissingBean
    public CircuitBreakerStateChangeListener circuitBreakerStateChangeListener(ApplicationEventPublisher eventPublisher) {
        return new CircuitBreakerStateChangeListener(eventPublisher);
    }

    @Bean
    @ConditionalOnBean({CircuitBreakerRegistry.class, CircuitBreakerStateChangeListener.class})
    public SmartInitializingSingleton circuitBreakerListenerRegistrar(
            CircuitBreakerRegistry circuitBreakerRegistry,
            CircuitBreakerStateChangeListener listener) {
        return () -> listener.registerListeners(circuitBreakerRegistry);
    }

    /**
     * Resilience4j 超时限制器注册表
     * 【超时保护】为 Feign 调用提供超时保护，防止单次调用阻塞过长时间
     *
     * 工作原理：
     * - 超时后自动取消正在执行的调用（cancelRunningFuture=true）
     * - 超时异常会被 Feign 框架捕获，触发重试或降级
     *
     * 与 OkHttp 超时的区别：
     * - OkHttp 超时：底层 HTTP 连接超时（connect/read/write）
     * - TimeLimiter 超时：应用层超时（包含业务逻辑执行时间）
     * 两者配合使用，提供双重超时保护
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "instancescale.feign.circuit-breaker", name = "enabled", havingValue = "true", matchIfMissing = true)
    public TimeLimiterRegistry timeLimiterRegistry() {
        TimeLimiterConfig defaultConfig = TimeLimiterConfig.custom()
                .timeoutDuration(Duration.ofSeconds(10))  // 默认超时 10 秒
                .cancelRunningFuture(true)  // 超时后自动取消正在执行的调用
                .build();

        return TimeLimiterRegistry.of(defaultConfig);
    }

    /**
     * 注册 Feign 统计收集器
     * 【Metrics 监控核心】基于 Micrometer 指标体系
     *
     * 采集的指标（7 个维度）：
     * - feign.client.requests:     请求总数（Counter，支持速率计算）
     * - feign.client.duration:     请求耗时分布（Timer，支持 P50/P95/P99）
     * - feign.client.success:      成功请求数（Counter）
     * - feign.client.failure:      失败请求数（Counter）
     * - feign.client.slow_calls:   慢调用数（Counter，超过 slowCallThreshold）
     * - feign.client.fallback:     降级触发数（Counter）
     * - feign.client.retry:        重试次数（Counter）
     *
     * 指标标签维度（Tags）：
     * - service:  目标服务名（如 order-service）
     * - method:   HTTP 方法（GET/POST/PUT/DELETE）
     * - uri:      请求路径（规范化后，数字替换为 {id}）
     * - status:   成功/失败/降级（success/failure/fallback）
     *
     * Prometheus 查询示例：
     * - rate(feign.client.requests_total[5m])  → 5 分钟请求速率
     * - histogram_quantile(0.95, feign.client.duration_seconds_bucket) → P95 耗时
     * - feign.client.failure_total / feign.client.requests_total → 失败率
     */
    @Bean
    @ConditionalOnClass(MeterRegistry.class)
    @ConditionalOnProperty(prefix = "instancescale.feign.statistics", name = "enabled", havingValue = "true", matchIfMissing = true)
    public FeignStatisticsCollector feignStatisticsCollector(
            @Autowired(required = false) MeterRegistry meterRegistry) {
        FeignEnhanceProperties.StatisticsConfig statsConfig = feignEnhanceProperties.getStatistics();
        log.info("[feign] 注册 FeignStatisticsCollector | metricsPrefix={} slowCallThreshold={}ms caller={}",
                statsConfig.getMetricsPrefix(),
                statsConfig.getSlowCallThreshold().toMillis(),
                applicationName);

        return new FeignStatisticsCollector(
                meterRegistry,
                statsConfig.getMetricsPrefix(),
                statsConfig.getSlowCallThreshold().toMillis(),
                applicationName
        );
    }

    /**
     * 注册 Feign 请求拦截器
     * 在每次 Feign 调用前注入链路追踪 ID、调用方服务名等请求头。
     */
    @Bean
    public FeignRequestInterceptor feignRequestInterceptor(
            @Autowired(required = false) FeignStatisticsCollector statisticsCollector,
            @Value("${instancescale.security.gateway-token:}") String gatewayToken) {
        return new FeignRequestInterceptor(statisticsCollector, applicationName, gatewayToken);
    }

    /**
     * 注册 Feign 响应拦截器
     * 在每次 Feign 调用后记录成功/失败指标和耗时。
     */
    @Bean
    @ConditionalOnProperty(prefix = "instancescale.feign.statistics", name = "enabled", havingValue = "true", matchIfMissing = true)
    public FeignResponseInterceptor feignResponseInterceptor(FeignStatisticsCollector statisticsCollector) {
        return new FeignResponseInterceptor(statisticsCollector, applicationName);
    }

    /**
     * 业务服务默认只扫描自己的包，{@code @Component} 形式的 Feign 端点不会被发现。
     */
    @Bean
    @ConditionalOnClass(name = "org.springframework.boot.actuate.endpoint.annotation.Endpoint")
    @ConditionalOnMissingBean(FeignStatisticsEndpoint.class)
    public FeignStatisticsEndpoint feignStatisticsEndpoint() {
        return new FeignStatisticsEndpoint();
    }

    @Bean
    @ConditionalOnClass(name = "org.springframework.boot.web.servlet.FilterRegistrationBean")
    @ConditionalOnMissingBean(name = "localFeignStatsFilter")
    public org.springframework.boot.web.servlet.FilterRegistrationBean<com.instancescale.feign.endpoint.LocalFeignStatsFilter> localFeignStatsFilter() {
        org.springframework.boot.web.servlet.FilterRegistrationBean<com.instancescale.feign.endpoint.LocalFeignStatsFilter> registration =
                new org.springframework.boot.web.servlet.FilterRegistrationBean<>(
                        new com.instancescale.feign.endpoint.LocalFeignStatsFilter());
        registration.setOrder(org.springframework.core.Ordered.HIGHEST_PRECEDENCE + 16);
        return registration;
    }
}
