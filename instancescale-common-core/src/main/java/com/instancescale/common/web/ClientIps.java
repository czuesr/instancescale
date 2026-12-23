package com.instancescale.common.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 当前请求的客户端 IP。默认使用直连地址，避免未校验的代理头污染限流键。
 */
public final class ClientIps {

    private ClientIps() {
    }

    public static String current() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servlet) {
            HttpServletRequest request = servlet.getRequest();
            String remote = request.getRemoteAddr();
            return remote == null || remote.isBlank() ? "unknown" : remote;
        }
        return "unknown";
    }
}
