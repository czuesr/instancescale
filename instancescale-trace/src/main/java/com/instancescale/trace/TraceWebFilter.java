package com.instancescale.trace;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * WebFlux / Gateway 入口：继承或生成 traceId，写入 MDC 与响应头。
 */
public class TraceWebFilter implements WebFilter, Ordered {

    private final TraceProperties properties;

    public TraceWebFilter(TraceProperties properties) {
        this.properties = properties;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String headerName = properties.getHeaderName();
        String inbound = request.getHeaders().getFirst(headerName);
        String traceId = (properties.isInherit() && TraceContext.isAcceptable(inbound))
                ? inbound.trim()
                : TraceContext.generateId();
        String spanId = TraceContext.generateId();
        if (properties.isWriteResponseHeader()) {
            ServerHttpResponse response = exchange.getResponse();
            response.getHeaders().set(headerName, traceId);
        }
        return chain.filter(exchange)
                .contextWrite(ctx -> ctx.put(TraceContext.TRACE_KEY, traceId).put(TraceContext.SPAN_KEY, spanId))
                .doOnSubscribe(s -> TraceContext.setCurrent(traceId, spanId))
                .doFinally(signal -> {
                    MDC.remove(TraceContext.TRACE_KEY);
                    MDC.remove(TraceContext.SPAN_KEY);
                });
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 20;
    }
}
