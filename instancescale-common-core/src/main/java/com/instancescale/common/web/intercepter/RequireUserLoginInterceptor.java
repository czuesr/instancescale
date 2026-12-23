package com.instancescale.common.web.intercepter;

import com.instancescale.common.annotation.RequireUserLogin;
import com.instancescale.common.context.UserContext;
import com.instancescale.model.errorcode.BaseErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;

/**
 * 在参数绑定和 {@code @Valid} 之前拦截未登录请求，避免受保护接口先返回 400。
 */
public class RequireUserLoginInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        RequireUserLogin annotation = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getMethod(), RequireUserLogin.class);
        if (annotation == null) {
            annotation = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), RequireUserLogin.class);
        }
        if (annotation == null) {
            return true;
        }
        UserContext context = UserContext.get();
        if (context != null && StringUtils.hasText(context.getUserNo())) {
            return true;
        }
        String message = StringUtils.hasText(annotation.message())
                ? annotation.message()
                : BaseErrorCode.USER_NOT_LOGIN.getErrorMsg();
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json");
        String body = "{\"code\":\"" + BaseErrorCode.USER_NOT_LOGIN.getErrorCode()
                + "\",\"message\":\"" + escape(message) + "\",\"data\":null}";
        response.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
        return false;
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
