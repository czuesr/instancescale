package com.instancescale.template.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.InetAddress;

/**
 * 默认环境只允许本机查看 JSON 指标和 Feign 统计。Prometheus 由框架过滤器限制为本机和内网。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class LocalMetricsFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        if (path != null && (path.equals("/metrics/json") || path.startsWith("/actuator/feignstats"))) {
            if (!loopback(request.getRemoteAddr())) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private static boolean loopback(String remote) {
        if (remote == null || remote.isBlank()) {
            return false;
        }
        try {
            return InetAddress.getByName(remote).isLoopbackAddress();
        } catch (Exception ex) {
            return false;
        }
    }
}
