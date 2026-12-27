package com.instancescale.feign.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.openfeign.FeignClientSpecification;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 把熔断 Capability 注册进每个 Feign Client 子上下文。
 * className 传 null，避免 OpenFeign 在根上下文按 FQCN 查找 BeanDefinition。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "instancescale.feign.circuit-breaker", name = "enabled", havingValue = "true", matchIfMissing = true)
public class FeignCircuitBreakerSpecificationConfiguration {

    @Bean
    public FeignClientSpecification instancescaleFeignCircuitBreakerSpecification() {
        return new FeignClientSpecification(
                "default_instancescaleCircuitBreaker",
                null,
                new Class<?>[] { FeignCircuitBreakerChildConfiguration.class });
    }
}
