package com.instancescale.common.reactor;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Reactor 重试机制自动配置类。
 *
 * <p>该配置类负责：</p>
 * <ul>
 *     <li>启用 {@link ReactorRetryProperties} 配置属性绑定</li>
 *     <li>根据配置属性创建默认的 {@link ReactorUtil.BackoffRetrySpec} Bean</li>
 * </ul>
 *
 * <p>使用方式：</p>
 * <ol>
 *     <li>在 {@code application.yml} 中配置 {@code instancescale.reactor.retry.*} 属性</li>
 *     <li>注入 {@link ReactorUtil.BackoffRetrySpec} 即可使用自定义配置</li>
 *     <li>应用可通过自定义同类型 Bean 覆盖默认配置</li>
 * </ol>
 *
 * <p><b>配置示例（application.yml）：</b></p>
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
 *       retry-on-timeout: true
 *       timeout: 30s
 *       log-tag: myService
 * </pre>
 *
 * <p><b>自动配置条件：</b></p>
 * <ul>
 *     <li>{@link AutoConfiguration}：Spring Boot 自动配置类</li>
 *     <li>{@link EnableConfigurationProperties}：启用配置属性绑定</li>
 * </ul>
 *
 * <p><b>自定义覆盖：</b>应用可以在自己的配置类中定义 {@link ReactorUtil.BackoffRetrySpec} 类型的 Bean，
 * 从而覆盖默认的重试配置。例如：</p>
 * <pre>
 * &#64;Configuration
 * public class MyReactorConfig {
 *     &#64;Bean
 *     public ReactorUtil.BackoffRetrySpec reactorBackoffRetrySpec(ReactorRetryProperties properties) {
 *         return ReactorUtil.BackoffRetrySpec.from(properties).withMaxRetries(10);
 *     }
 * }
 * </pre>
 *
 * @author InstanceScale
 * @see ReactorRetryProperties
 * @see ReactorUtil.BackoffRetrySpec
 */
@AutoConfiguration
@EnableConfigurationProperties({ReactorRetryProperties.class})
public class ReactorAutoConfiguration {

    /** 默认构造函数 */
    public ReactorAutoConfiguration() {
    }

    /**
     * 注册默认的指数退避重试配置 Bean。
     *
     * <p>使用 {@link ConditionalOnMissingBean} 注解确保只在容器中不存在
     * {@link ReactorUtil.BackoffRetrySpec} 类型的 Bean 时才创建，
     * 允许应用自定义重试配置覆盖默认值。</p>
     *
     * <p><b>配置来源：</b>从 {@link ReactorRetryProperties} 读取配置属性，
     * 通过 {@link ReactorUtil.BackoffRetrySpec#from} 方法构建配置实例。</p>
     *
     * <p><b>覆盖机制：</b>应用可以在自己的配置类中定义 {@link ReactorUtil.BackoffRetrySpec} Bean，
     * 例如：</p>
     * <pre>
     * &#64;Configuration
     * public class MyReactorConfig {
     *     &#64;Bean
     *     public ReactorUtil.BackoffRetrySpec reactorBackoffRetrySpec(ReactorRetryProperties properties) {
     *         return ReactorUtil.BackoffRetrySpec.from(properties).withMaxRetries(10);
     *     }
     * }
     * </pre>
     *
     * <p><b>使用方式：</b>在业务代码中注入此 Bean，用于构建带重试逻辑的 Mono/Flux：</p>
     * <pre>
     * &#64;Service
     * public class MyService {
     *     &#64;Autowired
     *     private ReactorUtil.BackoffRetrySpec retrySpec;
     *
     *     public Mono&lt;Data&gt; fetchData() {
     *         return ReactorUtil.monoWithRetry(() -&gt; webClient.get().retrieve().bodyToMono(Data.class), retrySpec);
     *     }
     * }
     * </pre>
     *
     * @param properties Spring 配置属性对象
     * @return 基于配置属性构建的 {@link ReactorUtil.BackoffRetrySpec} 实例
     * @see ReactorRetryProperties
     * @see ReactorUtil.BackoffRetrySpec#from
     */
    @Bean
    @ConditionalOnMissingBean
    public ReactorUtil.BackoffRetrySpec reactorBackoffRetrySpec(ReactorRetryProperties properties) {
        return ReactorUtil.BackoffRetrySpec.from(properties);
    }
}