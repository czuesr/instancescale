package com.instancescale.template.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsProcessor;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.cors.DefaultCorsProcessor;

import java.io.IOException;

/**
 * 非法 Origin 的普通请求继续处理，不回 CORS 头；预检失败仍拒绝。
 * <p>
 * 默认 {@link DefaultCorsProcessor} 会对带 Origin 的跨域请求直接 403，
 * 导致脚本或网关附带 Origin 时公开接口不可用。
 * </p>
 */
public class TemplateCorsProcessor implements CorsProcessor {

    private final DefaultCorsProcessor delegate = new DefaultCorsProcessor();

    @Override
    public boolean processRequest(CorsConfiguration config, HttpServletRequest request,
                                  HttpServletResponse response) throws IOException {
        if (config != null) {
            String origin = request.getHeader("Origin");
            if (origin != null && config.checkOrigin(origin) == null && !CorsUtils.isPreFlightRequest(request)) {
                return true;
            }
        }
        return delegate.processRequest(config, request, response);
    }
}
