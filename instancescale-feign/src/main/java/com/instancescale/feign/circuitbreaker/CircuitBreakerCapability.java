package com.instancescale.feign.circuitbreaker;

import com.instancescale.feign.config.FeignEnhanceProperties;
import feign.Capability;
import feign.Client;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

/**
 * 在 OpenFeign 构建 Client 时包一层熔断。重复 enrich 不会套两层。
 */
public final class CircuitBreakerCapability implements Capability {

    private final CircuitBreakerRegistry registry;
    private final FeignEnhanceProperties properties;

    public CircuitBreakerCapability(CircuitBreakerRegistry registry, FeignEnhanceProperties properties) {
        this.registry = registry;
        this.properties = properties;
    }

    @Override
    public Client enrich(Client client) {
        if (client instanceof CircuitBreakerClient) {
            return client;
        }
        return new CircuitBreakerClient(client, registry, properties);
    }
}
