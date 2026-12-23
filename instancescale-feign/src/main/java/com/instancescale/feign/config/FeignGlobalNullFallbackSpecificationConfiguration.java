package com.instancescale.feign.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.openfeign.FeignClientSpecification;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 全局兜底降级配置注册类
 * ============================================================
 * 将 FeignGlobalNullFallbackChildConfiguration 注册为 FeignClientSpecification，
 * 使其被注入到每个 Feign Client 的子上下文中。
 *
 * 工作机制：
 * ┌──────────────────────────────────────────────────────────┐
 * │  1. Spring Cloud OpenFeign 为每个 @FeignClient 创建       │
 * │     独立的子 ApplicationContext                            │
 * │  2. FeignClientSpecification 指定的配置类会被导入到       │
 * │     每个子上下文中                                        │
 * │  3. FeignGlobalNullFallbackChildConfiguration 中的        │
 * │     BeanPostProcessor 会拦截所有 FeignClientFactoryBean   │
 * │  4. 为未配置 fallback 的 Feign Client 自动注入            │
 * │     TypedNullFallbackFactory 兜底降级                    │
 * └──────────────────────────────────────────────────────────┘
 *
 * 条件激活：
 * - classpath 中必须有 Spring Cloud CircuitBreaker 类
 * - spring.cloud.openfeign.circuitbreaker.enabled=true
 * - instancescale.feign.null-fallback.enabled=true（默认 false，避免静默吞错）
 *
 * 注意：className 传 null，避免 Spring Cloud OpenFeign 4.x 的 AOT 初始化
 * 错误（在根上下文按 FQCN 查找 BeanDefinition 会导致启动失败）。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(CircuitBreaker.class)
@ConditionalOnExpression(
        "'${spring.cloud.openfeign.circuitbreaker.enabled:true}'.equalsIgnoreCase('true') "
                + "&& '${instancescale.feign.null-fallback.enabled:false}'.equalsIgnoreCase('true')")
public class FeignGlobalNullFallbackSpecificationConfiguration {

    @Bean
    public FeignClientSpecification instancescaleFeignGlobalNullFallbackSpecification() {
        // 【关键设计】className 传 null 的原因：
        // Spring Cloud OpenFeign 4.x 的 AOT 初始化会在根上下文按 FQCN 查找 BeanDefinition
        // 如果传入全限定类名，根上下文找不到同名 BeanDefinition 会导致启动失败
        // 传 null 后，子上下文只消费 getConfiguration() 返回的配置类数组
        // 这样 FeignGlobalNullFallbackChildConfiguration 会被注入到每个 Feign Client 的子上下文中
        return new FeignClientSpecification(
                 "default_instancescaleGlobalNullFallback",
                 null,
                new Class<?>[] { FeignGlobalNullFallbackChildConfiguration.class });
    }
}
