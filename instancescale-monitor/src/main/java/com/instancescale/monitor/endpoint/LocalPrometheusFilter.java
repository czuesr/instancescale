package com.instancescale.monitor.endpoint;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.InetAddress;

/**
 * Prometheus 采集端默认只接受本机和内网来源，避免指标直接暴露到公网。
 * Docker Compose 通过 {@code host.docker.internal} 抓取时，来源地址是内网网关。
 */
public class LocalPrometheusFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        if (path != null && path.startsWith("/actuator/prometheus") && !allowed(request.getRemoteAddr())) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        filterChain.doFilter(request, response);
    }

    static boolean allowed(String remote) {
        if (remote == null || remote.isBlank()) {
            return false;
        }
        try {
            InetAddress address = InetAddress.getByName(remote);
            if (address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()) {
                return true;
            }
            byte[] bytes = address.getAddress();
            return bytes.length == 16 && (bytes[0] & 0xfe) == 0xfc;
        } catch (Exception ex) {
            return false;
        }
    }
}
