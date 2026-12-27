package com.instancescale.feign.config;

import com.instancescale.feign.circuitbreaker.CircuitBreakerCapability;
import feign.Capability;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 注入到每个 Feign Client 子上下文。父上下文已经提供 Capability 时不再重复注册。
 */
@Configuration(proxyBeanMethods = false)
public class FeignCircuitBreakerChildConfiguration {

    @Bean
    @ConditionalOnBean(CircuitBreakerRegistry.class)
    @ConditionalOnMissingBean(name = "instancescaleCircuitBreakerCapability")
    public Capability instancescaleCircuitBreakerCapability(CircuitBreakerRegistry registry,
                                                            FeignEnhanceProperties properties) {
        return new CircuitBreakerCapability(registry, properties);
    }
}
