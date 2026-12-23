package com.instancescale.trace;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;

/**
 * 链路上下文 Servlet 过滤器。
 * <p>
 * 每次 HTTP 请求进入时执行以下逻辑：
 * <ol>
 *   <li>从请求 Header 中读取上游传入的 traceId</li>
 *   <li>如果允许继承且上游有 traceId，则复用；否则生成新的 traceId</li>
 *   <li>生成 spanId，将两者写入当前线程 MDC</li>
 *   <li>将 traceId 写入响应 Header（可配置关闭）</li>
 *   <li>执行后续过滤器链</li>
 *   <li>请求结束后清理 MDC 中的 traceId/spanId（不影响业务自定义键）</li>
 * </ol>
 * </p>
 *
 * @author InstanceScale
 */
public class TraceContextFilter extends OncePerRequestFilter {

    /** 链路追踪配置 */
    private final TraceProperties properties;

    /**
     * 构造函数。
     *
     * @param properties 链路追踪配置
     */
    public TraceContextFilter(TraceProperties properties) {
        this.properties = properties;
    }

    /**
     * 执行过滤逻辑：生成/继承 traceId，设置 MDC，透传响应头。
     *
     * @param request     HTTP 请求
     * @param response    HTTP 响应
     * @param filterChain 过滤器链
     * @throws ServletException 当过滤器链处理异常时抛出
     * @throws IOException      当 I/O 异常时抛出
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String headerName = properties.getHeaderName();
        // 从请求 Header 中读取上游传入的 traceId
        String inbound = request.getHeader(headerName);
        // 根据配置决定是继承上游 traceId 还是重新生成
        String traceId = (properties.isInherit() && TraceContext.isAcceptable(inbound))
                ? inbound.trim()
                : TraceContext.generateId();
        // 每次请求生成新的 spanId
        String spanId = TraceContext.generateId();

        // 将 traceId/spanId 写入当前线程 MDC
        TraceContext.setCurrent(traceId, spanId);
        // 将 traceId 写入响应 Header，方便前端/调用方排查问题
        if (properties.isWriteResponseHeader()) {
            response.setHeader(headerName, traceId);
        }
        // 记录本次设置的 MDC 键，请求结束后仅清理这些键（保留业务自定义键）
        Map<String, String> ownKeys = Map.of(TraceContext.TRACE_KEY, traceId, TraceContext.SPAN_KEY, spanId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            // 清理链路追踪相关的 MDC 键，避免线程复用时污染下次请求
            for (String key : ownKeys.keySet()) {
                MDC.remove(key);
            }
        }
    }

    /**
     * 判断请求是否应跳过链路过滤。
     * <p>
     * 匹配 {@link TraceProperties#getExcludePaths()} 中配置的路径前缀。
     * </p>
     *
     * @param request HTTP 请求
     * @return true 表示跳过过滤，false 表示正常过滤
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path == null) {
            return false;
        }
        // 遍历排除路径，精确匹配或前缀匹配则跳过
        for (String exclude : properties.getExcludePaths()) {
            if (path.equals(exclude) || path.startsWith(exclude + "/")) {
                return true;
            }
        }
        return false;
    }
}
