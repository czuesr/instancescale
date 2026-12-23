package com.instancescale.ratelimit.web;

import com.instancescale.model.api.response.ApiResult;
import com.instancescale.ratelimit.exception.RateLimitExceededException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 限流异常全局处理器。
 * <p>
 * 将 {@link RateLimitExceededException} 转为 HTTP 429 与统一 {@link ApiResult}，
 * 并设置 Retry-After。响应不回传内部限流 key。
 * </p>
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class RateLimitAdvice {

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ApiResult<Void>> handle(RateLimitExceededException ex) {
        String message = ex.getMessage() == null || ex.getMessage().isBlank()
                ? "请求过于频繁，请稍后再试"
                : ex.getMessage();
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header("Retry-After", Long.toString(ex.getRetryAfterSeconds()))
                .body(ApiResult.error("RATE_LIMITED", message));
    }
}
