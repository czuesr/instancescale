package com.instancescale.common.reactor;

import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;
import reactor.util.retry.RetryBackoffSpec;

/**
 * Reactor 响应式编程工具类，提供带指数退避重试的 {@link Mono} 和 {@link Flux} 调用封装。
 *
 * <p>该工具类封装了 Reactor 的重试机制，提供以下核心功能：</p>
 * <ul>
 *     <li>指数退避重试：自动按指数间隔重试失败的请求</li>
 *     <li>HTTP 状态码重试：支持按 HTTP 状态码（如 429、500、503、504）触发重试</li>
 *     <li>超时重试：支持对超时异常进行重试</li>
 *     <li>超时控制：可配置流式调用的空闲超时</li>
 *     <li>重试日志：提供标准化的重试日志输出</li>
 * </ul>
 *
 * <p>默认配置：</p>
 * <ul>
 *     <li>最大重试次数：5 次</li>
 *     <li>初始退避间隔：10 秒</li>
 *     <li>最大退避间隔：100 秒</li>
 *     <li>可重试的 HTTP 状态码：429、500、503、504</li>
 *     <li>默认不开启超时重试</li>
 * </ul>
 *
 * <p>使用示例：</p>
 * <pre>
 * // 使用默认重试策略
 * Flux&lt;Data&gt; result = ReactorUtil.fluxWithRetry(() -&gt; webClient.get().retrieve().bodyToFlux(Data.class));
 *
 * // 自定义重试策略
 * BackoffRetrySpec spec = BackoffRetrySpec.defaults().withMaxRetries(3).withTag("myService");
 * Mono&lt;Data&gt; result = ReactorUtil.monoWithRetry(() -&gt; webClient.get().retrieve().bodyToMono(Data.class), spec);
 * </pre>
 *
 * <p><b>指数退避算法说明：</b></p>
 * <ul>
 *     <li>第1次重试等待：initialBackoff（10秒）</li>
 *     <li>第2次重试等待：initialBackoff * 2（20秒）</li>
 *     <li>第3次重试等待：initialBackoff * 4（40秒）</li>
 *     <li>第4次重试等待：initialBackoff * 8（80秒）</li>
 *     <li>第5次重试等待：initialBackoff * 16（160秒，但不超过 maxBackoff）</li>
 * </ul>
 *
 * <p><b>线程安全：</b>本工具类是无状态的，所有方法都是线程安全的。</p>
 *
 * @author InstanceScale
 * @see BackoffRetrySpec
 * @see ReactorRetryProperties
 * @see ReactorAutoConfiguration
 */
public final class ReactorUtil {

    private static final Logger log = LoggerFactory.getLogger(ReactorUtil.class);

    /** 默认最大重试次数，超过此次数后不再重试 */
    public static final int DEFAULT_MAX_RETRIES = 5;

    /** 默认初始退避间隔（10秒），第一次重试前等待的时间 */
    public static final Duration DEFAULT_INITIAL_BACKOFF = Duration.ofSeconds(10);

    /** 默认最大退避间隔（100秒），退避间隔不会超过此值 */
    public static final Duration DEFAULT_MAX_BACKOFF = Duration.ofSeconds(100);

    /**
     * 默认可重试的 HTTP 状态码集合。
     * <ul>
     *     <li>429：请求过多（Too Many Requests），通常由限流触发</li>
     *     <li>500：服务器内部错误（Internal Server Error）</li>
     *     <li>503：服务不可用（Service Unavailable），通常由服务降级或维护触发</li>
     *     <li>504：网关超时（Gateway Timeout），通常由上游服务响应过慢触发</li>
     * </ul>
     */
    public static final Set<Integer> DEFAULT_RETRYABLE_HTTP_STATUS = Set.of(429, 500, 503, 504);

    /** 私有构造函数，防止工具类被实例化 */
    private ReactorUtil() {
    }

    /**
     * 使用默认重试策略执行 {@link Flux} 调用。
     *
     * @param source Flux 数据源提供者（使用 Supplier 以支持延迟求值）
     * @param <T>    数据类型
     * @return 带重试逻辑的 Flux
     */
    public static <T> Flux<T> fluxWithRetry(Supplier<Flux<T>> source) {
        return fluxWithRetry(source, BackoffRetrySpec.defaults());
    }

    /**
     * 使用自定义重试策略执行 {@link Flux} 调用。
     *
     * <p>执行流程：</p>
     * <ol>
     *     <li>通过 {@link Flux#defer} 延迟创建 Flux，确保每次重试都重新订阅</li>
     *     <li>应用超时配置（如果设置了 timeout）</li>
     *     <li>通过 {@link Flux#retryWhen} 应用重试策略</li>
     * </ol>
     *
     * @param source Flux 数据源提供者
     * @param spec   自定义重试配置
     * @param <T>    数据类型
     * @return 带重试逻辑的 Flux
     */
    public static <T> Flux<T> fluxWithRetry(Supplier<Flux<T>> source, BackoffRetrySpec spec) {
        // defer 确保每次重试都创建新的 Flux 实例
        return Flux.defer(source)
                // 应用超时控制
                .transform(flux -> applyTimeout(flux, spec.timeout()))
                // 应用指数退避重试策略
                .retryWhen(buildRetry(spec));
    }

    /**
     * 使用默认重试策略执行 {@link Mono} 调用。
     *
     * @param source Mono 数据源提供者
     * @param <T>    数据类型
     * @return 带重试逻辑的 Mono
     */
    public static <T> Mono<T> monoWithRetry(Supplier<Mono<T>> source) {
        return monoWithRetry(source, BackoffRetrySpec.defaults());
    }

    /**
     * 使用自定义重试策略执行 {@link Mono} 调用。
     *
     * @param source Mono 数据源提供者
     * @param spec   自定义重试配置
     * @param <T>    数据类型
     * @return 带重试逻辑的 Mono
     */
    public static <T> Mono<T> monoWithRetry(Supplier<Mono<T>> source, BackoffRetrySpec spec) {
        return Mono.defer(source)
                .transform(mono -> applyTimeout(mono, spec.timeout()))
                .retryWhen(buildRetry(spec));
    }

    /**
     * 判断异常中是否包含可重试的 HTTP 状态码。
     *
     * <p>通过遍历异常链，尝试从 {@code WebClientResponseException} 中提取 HTTP 状态码。
     * 使用反射方式获取状态码，避免强依赖 spring-webflux 库。</p>
     *
     * @param throwable  异常对象
     * @param statusCodes 可重试的 HTTP 状态码集合
     * @return true 表示异常包含可重试的 HTTP 状态码
     */
    public static boolean isRetryableHttpError(Throwable throwable, Set<Integer> statusCodes) {
        Integer status = resolveHttpStatusCode(throwable);
        return status != null && statusCodes.contains(status);
    }

    /**
     * 创建默认的临时性 HTTP 错误重试谓词。
     *
     * <p>默认可重试的 HTTP 状态码：429（请求过多）、500（服务器内部错误）、
     * 503（服务不可用）、504（网关超时）。</p>
     *
     * @return 重试谓词
     */
    public static Predicate<Throwable> defaultTransientHttpRetryPredicate() {
        return retryableHttpStatus(DEFAULT_RETRYABLE_HTTP_STATUS);
    }

    /**
     * 根据指定的 HTTP 状态码集合创建重试谓词。
     *
     * @param statusCodes 可重试的 HTTP 状态码集合
     * @return 重试谓词
     */
    public static Predicate<Throwable> retryableHttpStatus(Set<Integer> statusCodes) {
        return throwable -> isRetryableHttpError(throwable, statusCodes);
    }

    /**
     * 判断异常链中是否包含超时类错误。
     *
     * <p>检查策略：</p>
     * <ul>
     *     <li>直接检查是否为 {@link java.util.concurrent.TimeoutException} 的实例</li>
     *     <li>通过类名后缀 "TimeoutException" 匹配其他超时异常（兼容第三方库的超时异常）</li>
     * </ul>
     *
     * @param throwable 异常对象
     * @return true 表示异常链中包含超时类错误
     */
    public static boolean isTimeoutError(Throwable throwable) {
        // 遍历异常链
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            // 直接匹配标准超时异常
            if (current instanceof java.util.concurrent.TimeoutException) {
                return true;
            }
            // 通过类名后缀匹配其他超时异常（如 WebClient 超时异常）
            if (current.getClass().getSimpleName().endsWith("TimeoutException")) {
                return true;
            }
        }
        return false;
    }

    /**
     * 构建复合重试谓词，支持 HTTP 状态码重试和可选的超时重试。
     *
     * @param statusCodes    可重试的 HTTP 状态码集合
     * @param retryOnTimeout 是否对超时异常进行重试
     * @return 复合重试谓词
     */
    public static Predicate<Throwable> buildRetryPredicate(Set<Integer> statusCodes, boolean retryOnTimeout) {
        Predicate<Throwable> predicate = retryableHttpStatus(statusCodes);
        if (retryOnTimeout) {
            predicate = predicate.or(ReactorUtil::isTimeoutError);
        }
        return predicate;
    }

    /**
     * 创建默认的重试日志回调。
     *
     * <p>输出格式：[标签] 触发重试 (失败原因), 第N次重试，等待后继续</p>
     *
     * @param tag 日志标签，用于标识调用来源
     * @return 重试信号消费者
     */
    public static Consumer<Retry.RetrySignal> defaultRetryLogger(String tag) {
        return signal -> {
            Throwable cause = signal.failure();
            String reason = formatFailureReason(cause);
            log.warn("[{}] 触发重试 ({}), 第{}次重试，等待后继续", tag, reason, signal.totalRetries() + 1);
        };
    }

    /**
     * 根据配置构建指数退避重试策略。
     *
     * @param spec 重试配置
     * @return 重试策略对象
     */
    private static Retry buildRetry(BackoffRetrySpec spec) {
        // 创建指数退避重试规格
        RetryBackoffSpec retrySpec = Retry.backoff(spec.maxRetries(), spec.initialBackoff())
                .maxBackoff(spec.maxBackoff());
        // 如果配置了重试前回调，添加到重试规格中
        if (spec.onBeforeRetry() != null) {
            retrySpec = retrySpec.doBeforeRetry(spec.onBeforeRetry());
        }
        // 应用重试条件过滤器
        return retrySpec.filter(spec.retryPredicate());
    }

    /**
     * 从异常链中解析 HTTP 状态码。
     *
     * @param throwable 异常对象
     * @return HTTP 状态码，若无法解析则返回 null
     */
    private static Integer resolveHttpStatusCode(Throwable throwable) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            Integer status = tryExtractWebClientStatus(current);
            if (status != null) {
                return status;
            }
        }
        return null;
    }

    /**
     * 尝试从 WebClientResponseException 中提取 HTTP 状态码。
     *
     * <p>使用反射方式获取，避免强依赖 spring-webflux 库的编译时依赖。</p>
     *
     * @param throwable 异常对象
     * @return HTTP 状态码，若无法提取则返回 null
     */
    private static Integer tryExtractWebClientStatus(Throwable throwable) {
        // 检查是否为 WebClientResponseException（通过全限定类名匹配，避免类加载问题）
        if (!"org.springframework.web.reactive.function.client.WebClientResponseException".equals(throwable.getClass().getName())) {
            return null;
        }
        try {
            // 通过反射调用 getStatusCode() 方法获取状态码对象
            Object statusCode = throwable.getClass().getMethod("getStatusCode").invoke(throwable);
            // 再通过反射调用 value() 方法获取状态码数值
            return (Integer) statusCode.getClass().getMethod("value").invoke(statusCode);
        } catch (ReflectiveOperationException ignored) {
            // 反射失败时返回 null
            return null;
        }
    }

    /**
     * 为 Flux 应用超时控制。
     *
     * @param flux    原始 Flux
     * @param timeout 超时时间，为 null 则不应用超时
     * @param <T>     数据类型
     * @return 应用超时后的 Flux
     */
    private static <T> Flux<T> applyTimeout(Flux<T> flux, Duration timeout) {
        return timeout != null ? flux.timeout(timeout) : flux;
    }

    /**
     * 为 Mono 应用超时控制。
     *
     * @param mono    原始 Mono
     * @param timeout 超时时间，为 null 则不应用超时
     * @param <T>     数据类型
     * @return 应用超时后的 Mono
     */
    private static <T> Mono<T> applyTimeout(Mono<T> mono, Duration timeout) {
        return timeout != null ? mono.timeout(timeout) : mono;
    }

    /**
     * 格式化异常的失败原因，用于日志输出。
     *
     * @param cause 异常原因
     * @return 格式化后的失败原因字符串
     */
    private static String formatFailureReason(Throwable cause) {
        // 超时异常返回 "timeout"
        if (isTimeoutError(cause)) {
            return "timeout";
        }
        // HTTP 异常返回状态码
        Integer status = resolveHttpStatusCode(cause);
        if (status != null) {
            return String.valueOf(status);
        }
        // 其他异常返回异常消息
        return cause.getMessage();
    }

    /**
     * 指数退避重试配置（不可变记录类）。
     *
     * <p>封装了重试所需的所有参数，支持通过链式调用创建自定义配置。</p>
     *
     * @param maxRetries      最大重试次数
     * @param initialBackoff  初始退避间隔
     * @param maxBackoff      最大退避间隔
     * @param retryPredicate  重试条件谓词（决定哪些异常触发重试）
     * @param onBeforeRetry   重试前回调（可用于日志记录、指标采集等）
     * @param timeout         流式调用的空闲超时时间
     * @param retryOnTimeout  是否对超时异常进行重试
     * @param tag             日志标签，用于标识调用来源
     */
    public record BackoffRetrySpec(int maxRetries, Duration initialBackoff, Duration maxBackoff,
                                   Predicate<Throwable> retryPredicate, Consumer<Retry.RetrySignal> onBeforeRetry,
                                   Duration timeout, boolean retryOnTimeout, String tag) {

        /**
         * 创建默认的重试配置。
         *
         * @return 默认配置实例
         */
        public static BackoffRetrySpec defaults() {
            return new BackoffRetrySpec(DEFAULT_MAX_RETRIES, DEFAULT_INITIAL_BACKOFF, DEFAULT_MAX_BACKOFF,
                    defaultTransientHttpRetryPredicate(), null, null, false, null);
        }

        /**
         * 根据 {@link ReactorRetryProperties} 配置创建重试配置。
         *
         * @param properties Spring 配置属性
         * @return 配置实例
         */
        public static BackoffRetrySpec from(ReactorRetryProperties properties) {
            return from(properties, properties.getLogTag());
        }

        /**
         * 根据 {@link ReactorRetryProperties} 配置和指定标签创建重试配置。
         *
         * @param properties Spring 配置属性
         * @param tag        日志标签
         * @return 配置实例
         */
        public static BackoffRetrySpec from(ReactorRetryProperties properties, String tag) {
            // 将配置中的可重试状态码列表转换为不可变 Set
            Set<Integer> statusCodes = Set.copyOf(properties.getRetryableHttpStatus());
            // 构建重试条件谓词
            BackoffRetrySpec spec = new BackoffRetrySpec(
                    properties.getMaxRetries(),
                    properties.getInitialBackoff(),
                    properties.getMaxBackoff(),
                    buildRetryPredicate(statusCodes, properties.isRetryOnTimeout()),
                    null,
                    properties.getTimeout(),
                    properties.isRetryOnTimeout(),
                    null);
            // 如果指定了标签则添加
            if (tag != null && !tag.isBlank()) {
                return spec.withTag(tag);
            }
            return spec;
        }

        /**
         * 创建带有指定标签的新配置实例。
         *
         * @param tag 日志标签
         * @return 新的配置实例
         */
        public BackoffRetrySpec withTag(String tag) {
            return new BackoffRetrySpec(maxRetries, initialBackoff, maxBackoff, retryPredicate, onBeforeRetry, timeout, retryOnTimeout, tag);
        }

        /**
         * 创建带有指定最大重试次数的新配置实例。
         *
         * @param maxRetries 最大重试次数
         * @return 新的配置实例
         */
        public BackoffRetrySpec withMaxRetries(int maxRetries) {
            return new BackoffRetrySpec(maxRetries, initialBackoff, maxBackoff, retryPredicate, onBeforeRetry, timeout, retryOnTimeout, tag);
        }

        /**
         * 创建带有指定退避间隔的新配置实例。
         *
         * @param initialBackoff 初始退避间隔
         * @param maxBackoff     最大退避间隔
         * @return 新的配置实例
         */
        public BackoffRetrySpec withBackoff(Duration initialBackoff, Duration maxBackoff) {
            return new BackoffRetrySpec(maxRetries, initialBackoff, maxBackoff, retryPredicate, onBeforeRetry, timeout, retryOnTimeout, tag);
        }

        /**
         * 创建带有指定重试条件的新配置实例。
         *
         * @param retryPredicate 重试条件谓词
         * @return 新的配置实例
         */
        public BackoffRetrySpec withRetryPredicate(Predicate<Throwable> retryPredicate) {
            return new BackoffRetrySpec(maxRetries, initialBackoff, maxBackoff, retryPredicate, onBeforeRetry, timeout, retryOnTimeout, tag);
        }

        /**
         * 创建带有指定重试前回调的新配置实例。
         *
         * @param onBeforeRetry 重试前回调
         * @return 新的配置实例
         */
        public BackoffRetrySpec withOnBeforeRetry(Consumer<Retry.RetrySignal> onBeforeRetry) {
            return new BackoffRetrySpec(maxRetries, initialBackoff, maxBackoff, retryPredicate, onBeforeRetry, timeout, retryOnTimeout, tag);
        }

        /**
         * 创建带有指定超时时间的新配置实例。
         *
         * @param timeout 超时时间
         * @return 新的配置实例
         */
        public BackoffRetrySpec withTimeout(Duration timeout) {
            return new BackoffRetrySpec(maxRetries, initialBackoff, maxBackoff, retryPredicate, onBeforeRetry, timeout, retryOnTimeout, tag);
        }

        /**
         * 创建带有指定超时重试开关的新配置实例。
         *
         * @param retryOnTimeout 是否对超时异常进行重试
         * @return 新的配置实例
         */
        public BackoffRetrySpec withRetryOnTimeout(boolean retryOnTimeout) {
            return new BackoffRetrySpec(maxRetries, initialBackoff, maxBackoff, retryPredicate, onBeforeRetry, timeout, retryOnTimeout, tag);
        }
    }
}