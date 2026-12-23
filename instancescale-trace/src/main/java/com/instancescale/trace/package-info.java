/**
 * 链路追踪：把 trace id 放进 MDC，并沿 HTTP 调用透传。
 * <p>
 * Servlet 用 {@code TraceContextFilter}，WebFlux 用 {@code TraceWebFilter}。
 * {@code TraceRestTemplateInterceptor} 挂到 {@code RestTemplate}。
 * {@code MdcTraceTaskDecorator} 把 MDC 带到异步线程；{@code TraceContext.restore} 遇到空上下文会 {@code clear}，避免串到下一个请求。
 * 前缀 {@code instancescale.trace}，默认开启。见仓库根 {@code CAPABILITY.md}。
 */
package com.instancescale.trace;
