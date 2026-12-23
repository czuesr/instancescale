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

/**
 * Knife4j 文档入口是 {@code /doc.html}。SpringDoc 会把 {@code /swagger-ui.html}
 * 转到 {@code /swagger-ui/index.html}，这里在过滤器层直接改到可用页面。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SwaggerUiRedirectConfig extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        if ("/swagger-ui.html".equals(path) || "/swagger-ui/index.html".equals(path) || "/swagger-ui/".equals(path)) {
            response.sendRedirect("/doc.html");
            return;
        }
        filterChain.doFilter(request, response);
    }
}
