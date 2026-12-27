package com.instancescale.feign.circuitbreaker;

import com.instancescale.feign.config.FeignEnhanceProperties;
import feign.Client;
import feign.Request;
import feign.Response;
import feign.Target;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CircuitBreakerClientTest {

    @Test
    void openCircuitSkipsRemoteCall() throws Exception {
        CircuitBreakerRegistry registry = registry();
        AtomicInteger calls = new AtomicInteger();
        Client delegate = (request, options) -> {
            calls.incrementAndGet();
            throw new IOException("down");
        };
        CircuitBreakerClient client = new CircuitBreakerClient(delegate, registry, new FeignEnhanceProperties());
        Request request = request("user-service");

        assertThatThrownBy(() -> client.execute(request, new Request.Options()))
                .isInstanceOf(IOException.class);
        assertThatThrownBy(() -> client.execute(request, new Request.Options()))
                .isInstanceOf(IOException.class);
        assertThat(registry.circuitBreaker("user-service").getState().name()).isEqualTo("OPEN");

        assertThatThrownBy(() -> client.execute(request, new Request.Options()))
                .isInstanceOf(CallNotPermittedException.class);
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    void http500CountsAsFailureButStillReturnsResponse() throws Exception {
        CircuitBreakerRegistry registry = registry();
        Client delegate = (request, options) -> Response.builder()
                .status(503)
                .reason("unavailable")
                .request(request)
                .headers(Collections.emptyMap())
                .build();
        CircuitBreakerClient client = new CircuitBreakerClient(delegate, registry, new FeignEnhanceProperties());
        Request request = request("order-service");

        assertThat(client.execute(request, new Request.Options()).status()).isEqualTo(503);
        assertThat(client.execute(request, new Request.Options()).status()).isEqualTo(503);
        assertThat(registry.circuitBreaker("order-service").getMetrics().getNumberOfFailedCalls()).isEqualTo(2);
    }

    @Test
    void disabledServiceBypassesBreaker() throws Exception {
        CircuitBreakerRegistry registry = registry();
        FeignEnhanceProperties properties = new FeignEnhanceProperties();
        FeignEnhanceProperties.ServiceConfig serviceConfig = new FeignEnhanceProperties.ServiceConfig();
        serviceConfig.setCircuitBreakerEnabled(false);
        properties.getServices().put("user-service", serviceConfig);

        AtomicInteger calls = new AtomicInteger();
        Client delegate = (request, options) -> {
            calls.incrementAndGet();
            throw new IOException("down");
        };
        CircuitBreakerClient client = new CircuitBreakerClient(delegate, registry, properties);
        Request request = request("user-service");

        assertThatThrownBy(() -> client.execute(request, new Request.Options())).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> client.execute(request, new Request.Options())).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> client.execute(request, new Request.Options())).isInstanceOf(IOException.class);
        assertThat(calls.get()).isEqualTo(3);
        assertThat(registry.find("user-service")).isEmpty();
    }

    @Test
    void capabilityDoesNotWrapTwice() {
        CircuitBreakerCapability capability = new CircuitBreakerCapability(registry(), new FeignEnhanceProperties());
        Client raw = (request, options) -> null;
        Client wrapped = capability.enrich(raw);
        assertThat(wrapped).isInstanceOf(CircuitBreakerClient.class);
        assertThat(capability.enrich(wrapped)).isSameAs(wrapped);
    }

    private static CircuitBreakerRegistry registry() {
        return CircuitBreakerRegistry.of(CircuitBreakerConfig.custom()
                .slidingWindowSize(2)
                .minimumNumberOfCalls(2)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofMinutes(1))
                .recordExceptions(IOException.class)
                .build());
    }

    private static Request request(String serviceName) {
        return Request.create(
                Request.HttpMethod.GET,
                "http://" + serviceName + "/api",
                Collections.emptyMap(),
                null,
                StandardCharsets.UTF_8,
                new feign.RequestTemplate().feignTarget(
                        new Target.HardCodedTarget<>(Object.class, serviceName, "http://" + serviceName)));
    }
}
