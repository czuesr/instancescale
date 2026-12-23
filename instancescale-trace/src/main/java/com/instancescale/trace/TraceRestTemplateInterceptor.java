package com.instancescale.trace;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;

/**
 * RestTemplate 链路透传拦截器。
 * <p>
 * 在 RestTemplate 发起 HTTP 请求时，自动将当前线程 MDC 中的 traceId
 * 设置到请求 Header 中，实现跨服务的链路追踪透传。
 * </p>
 * <p>
 * 下游服务若同样接入 instancescale-trace，其 {@link TraceContextFilter} 会自动
 * 继承该 Header 中的 traceId，从而串联「网关 → 下游服务」的完整调用链。
 * </p>
 *
 * @author InstanceScale
 */
public class TraceRestTemplateInterceptor implements ClientHttpRequestInterceptor {

    /** 链路追踪配置 */
    private final TraceProperties properties;

    /**
     * 构造函数，注入配置。
     *
     * @param properties 链路追踪配置
     */
    public TraceRestTemplateInterceptor(TraceProperties properties) {
        this.properties = properties;
    }

    /**
     * 默认构造函数，使用默认配置。
     */
    public TraceRestTemplateInterceptor() {
        this(new TraceProperties());
    }

    /**
     * 拦截请求，将 traceId 透传到下游。
     *
     * @param request   HTTP 请求对象
     * @param body      请求体字节数组
     * @param execution 请求执行器
     * @return HTTP 响应
     * @throws IOException 当请求执行异常时抛出
     */
    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body,
                                        ClientHttpRequestExecution execution) throws IOException {
        // 获取当前线程的 traceId
        String traceId = TraceContext.currentTraceId();
        // 仅在 traceId 存在且请求 Header 中尚未设置时才透传，避免覆盖手动设置的值
        if (traceId != null && !traceId.isBlank() && request.getHeaders().get(properties.getHeaderName()) == null) {
            request.getHeaders().set(properties.getHeaderName(), traceId);
        }
        // 继续执行实际的 HTTP 请求
        return execution.execute(request, body);
    }
}
