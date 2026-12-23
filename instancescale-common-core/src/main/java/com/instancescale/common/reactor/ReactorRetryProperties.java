package com.instancescale.common.reactor;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Reactor 重试配置属性类，用于通过 Spring Boot 配置文件自定义重试行为。
 *
 * <p>通过在 {@code application.yml} 或 {@code application.properties} 中配置
 * {@code instancescale.reactor.retry.*} 前缀的属性，可以灵活调整重试策略。</p>
 *
 * <p>配置示例（application.yml）：</p>
 * <pre>
 * instancescale:
 *   reactor:
 *     retry:
 *       max-retries: 3
 *       initial-backoff: 5s
 *       max-backoff: 60s
 *       retryable-http-status:
 *         - 429
 *         - 500
 *         - 503
 *       retry-on-timeout: true
 *       timeout: 30s
 *       log-tag: myService
 * </pre>
 *
 * <p><b>配置属性说明：</b></p>
 * <ul>
 *     <li>max-retries：最大重试次数，超过此次数后不再重试</li>
 *     <li>initial-backoff：初始退避间隔，每次重试后间隔会按指数增长</li>
 *     <li>max-backoff：最大退避间隔，退避间隔不会超过此值</li>
 *     <li>retryable-http-status：可重试的 HTTP 状态码列表</li>
 *     <li>retry-on-timeout：是否对超时类异常触发重试</li>
 *     <li>timeout：流式调用的空闲超时时间</li>
 *     <li>log-tag：全局默认日志标签</li>
 * </ul>
 *
 * <p><b>自动配置：</b>本类通过 {@link org.springframework.boot.context.properties.ConfigurationProperties}
 * 自动绑定配置属性，并由 {@link ReactorAutoConfiguration} 创建默认的 {@link ReactorUtil.BackoffRetrySpec} Bean。</p>
 *
 * @author InstanceScale
 * @see ReactorUtil.BackoffRetrySpec
 * @see ReactorAutoConfiguration
 */
@Data
@ConfigurationProperties(prefix = "instancescale.reactor.retry")
public class ReactorRetryProperties {

    /**
     * 最大重试次数，默认 5 次。
     * <p>超过此次数后，重试机制将停止，异常会直接抛出给调用方。</p>
     *
     * <p><b>配置建议：</b></p>
     * <ul>
     *     <li>对于非关键业务，建议设置为 2-3 次，避免长时间等待</li>
     *     <li>对于关键业务，可以设置为 5-10 次，提高成功率</li>
     *     <li>设置过大可能导致长时间阻塞，影响系统吞吐量</li>
     * </ul>
     */
    private int maxRetries = 5;

    /**
     * 初始退避间隔，默认 10 秒。每次重试后间隔会按指数增长，直到达到 maxBackoff。
     *
     * <p><b>退避算法：</b>第 N 次重试的等待时间为 initialBackoff * 2^(N-1)，
     * 但不超过 maxBackoff。</p>
     *
     * <p><b>配置建议：</b></p>
     * <ul>
     *     <li>对于实时性要求高的接口，建议设置为 1-3 秒</li>
     *     <li>对于后台批量任务，可以设置为 10-30 秒</li>
     *     <li>设置过小可能导致频繁重试，增加系统负载</li>
     * </ul>
     */
    private Duration initialBackoff = Duration.ofSeconds(10);

    /**
     * 最大退避间隔，默认 160 秒。退避间隔不会超过此值。
     *
     * <p><b>作用：</b>防止在极端情况下（如服务长时间不可用）退避间隔过长，
     * 导致重试时间超出可接受范围。</p>
     *
     * <p><b>配置建议：</b></p>
     * <ul>
     *     <li>建议设置为 initialBackoff 的 10-20 倍</li>
     *     <li>设置过小可能导致退避间隔无法有效增长</li>
     *     <li>设置过大可能导致重试时间过长</li>
     * </ul>
     */
    private Duration maxBackoff = Duration.ofSeconds(160);

    /**
     * 可重试的 HTTP 状态码列表，默认包含 429（限流）、500（服务器错误）、503（服务不可用）、504（网关超时）。
     *
     * <p><b>状态码说明：</b></p>
     * <ul>
     *     <li>429：请求过多（Too Many Requests），通常由限流触发</li>
     *     <li>500：服务器内部错误（Internal Server Error）</li>
     *     <li>503：服务不可用（Service Unavailable），通常由服务降级或维护触发</li>
     *     <li>504：网关超时（Gateway Timeout），通常由上游服务响应过慢触发</li>
     * </ul>
     *
     * <p><b>配置建议：</b></p>
     * <ul>
     *     <li>根据业务需求调整可重试的状态码</li>
     *     <li>某些状态码（如 400、401、403）通常不应重试</li>
     *     <li>可以添加自定义状态码（如 502 Bad Gateway）</li>
     * </ul>
     */
    private List<Integer> retryableHttpStatus = new ArrayList<>(List.of(429, 500, 503, 504));

    /**
     * 是否对超时类异常触发重试。
     *
     * <p>当设置为 true 时，如果上游调用（如 WebClient）抛出超时异常，
     * 也会触发重试机制。默认为 true。</p>
     *
     * <p><b>超时类型：</b></p>
     * <ul>
     *     <li>{@link java.util.concurrent.TimeoutException}：标准超时异常</li>
     *     <li>类名以 "TimeoutException" 结尾的异常：兼容第三方库的超时异常</li>
     * </ul>
     *
     * <p><b>配置建议：</b></p>
     * <ul>
     *     <li>对于网络不稳定的服务，建议保持 true</li>
     *     <li>对于实时性要求极高的服务，可以设置为 false，快速失败</li>
     * </ul>
     */
    private boolean retryOnTimeout = true;

    /**
     * 流式调用的空闲超时时间。
     *
     * <p>当连续 {@code timeout} 时间内没有新元素从 Flux/Mono 中发出时，
     * 将触发超时异常。如果不配置此值，则不额外施加 Reactor 超时，
     * 仅在上游（如 WebClient）抛出超时时按 {@code retryOnTimeout} 配置处理。</p>
     *
     * <p><b>与 retryOnTimeout 的关系：</b></p>
     * <ul>
     *     <li>如果设置了 timeout，超时异常会由 Reactor 抛出</li>
     *     <li>如果 retryOnTimeout = true，超时异常会触发重试</li>
     *     <li>如果 retryOnTimeout = false，超时异常会直接抛出</li>
     * </ul>
     *
     * <p><b>配置建议：</b></p>
     * <ul>
     *     <li>对于长时间运行的流式调用，建议设置较大的 timeout</li>
     *     <li>对于短时间调用，可以设置为 10-30 秒</li>
     *     <li>不配置则使用上游的超时设置</li>
     * </ul>
     */
    private Duration timeout;

    /**
     * 全局默认日志标签，用于重试日志输出中标识调用来源。
     *
     * <p>可在具体调用处通过 {@code BackoffRetrySpec.withTag()} 方法覆盖。</p>
     *
     * <p><b>日志格式：</b>[标签] 触发重试 (失败原因), 第N次重试，等待后继续</p>
     *
     * <p><b>配置建议：</b></p>
     * <ul>
     *     <li>建议使用服务名称或模块名称作为标签</li>
     *     <li>便于在日志系统中按标签筛选和统计重试情况</li>
     * </ul>
     */
    private String logTag;
}