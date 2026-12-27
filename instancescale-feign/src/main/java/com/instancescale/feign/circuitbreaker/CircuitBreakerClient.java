package com.instancescale.feign.circuitbreaker;

import com.instancescale.feign.config.FeignEnhanceProperties;
import feign.Client;
import feign.Request;
import feign.Response;
import feign.Target;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

import java.io.IOException;
import java.net.URI;
import java.util.concurrent.TimeUnit;

/**
 * 把真实 Feign HTTP 调用放进 Resilience4j 熔断器。
 * OPEN 时直接拒绝，异常继续抛给重试和 fallback，不在这里吞掉。
 */
public final class CircuitBreakerClient implements Client {

    private final Client delegate;
    private final CircuitBreakerRegistry registry;
    private final FeignEnhanceProperties properties;

    public CircuitBreakerClient(Client delegate,
                                CircuitBreakerRegistry registry,
                                FeignEnhanceProperties properties) {
        this.delegate = delegate;
        this.registry = registry;
        this.properties = properties;
    }

    public Client getDelegate() {
        return delegate;
    }

    @Override
    public Response execute(Request request, Request.Options options) throws IOException {
        String serviceName = resolveServiceName(request);
        if (!breakerEnabled(serviceName)) {
            return delegate.execute(request, options);
        }
        CircuitBreaker circuitBreaker = registry.circuitBreaker(serviceName);
        circuitBreaker.acquirePermission();
        long start = System.nanoTime();
        try {
            Response response = delegate.execute(request, options);
            long duration = System.nanoTime() - start;
            if (response.status() >= 500) {
                circuitBreaker.onError(duration, TimeUnit.NANOSECONDS,
                        new IOException("HTTP " + response.status()));
            } else {
                circuitBreaker.onSuccess(duration, TimeUnit.NANOSECONDS);
            }
            return response;
        } catch (IOException | RuntimeException ex) {
            circuitBreaker.onError(System.nanoTime() - start, TimeUnit.NANOSECONDS, ex);
            throw ex;
        } catch (Error error) {
            circuitBreaker.releasePermission();
            throw error;
        }
    }

    private boolean breakerEnabled(String serviceName) {
        if (properties == null || properties.getServices() == null) {
            return true;
        }
        FeignEnhanceProperties.ServiceConfig serviceConfig = properties.getServices().get(serviceName);
        return serviceConfig == null || !Boolean.FALSE.equals(serviceConfig.getCircuitBreakerEnabled());
    }

    static String resolveServiceName(Request request) {
        if (request != null) {
            if (request.requestTemplate() != null) {
                Target<?> target = request.requestTemplate().feignTarget();
                if (target != null && target.name() != null && !target.name().isBlank()) {
                    return target.name();
                }
            }
            if (request.url() != null) {
                try {
                    URI uri = URI.create(request.url());
                    if (uri.getHost() != null && !uri.getHost().isBlank()) {
                        return uri.getHost();
                    }
                } catch (IllegalArgumentException ignored) {
                    // Fall through to the raw URL.
                }
                return request.url();
            }
        }
        return "unknown";
    }
}
