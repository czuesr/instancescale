package com.instancescale.monitor.endpoint;

import com.instancescale.monitor.config.MonitorProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.InetAddress;

/**
 * JSON 指标默认只允许本机访问。Prometheus 采集端点由 {@link LocalPrometheusFilter} 限制来源。
 */
public class LocalMetricsJsonFilter extends OncePerRequestFilter {

    private final String path;

    public LocalMetricsJsonFilter(MonitorProperties properties) {
        this.path = properties.getApi().getPath();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (path.equals(request.getRequestURI()) && !loopback(request.getRemoteAddr())) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        filterChain.doFilter(request, response);
    }

    static boolean loopback(String remote) {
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
