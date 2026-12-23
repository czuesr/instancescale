package com.instancescale.common.exception;

import com.instancescale.model.api.response.ApiResult;
import com.instancescale.model.errorcode.BaseErrorCode;
import com.instancescale.model.exception.InstanceScaleException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 全局异常映射：业务错误码透出，系统异常不泄漏内部细节。
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void businessExceptionKeepsErrorCode() {
        ResponseEntity<ApiResult<?>> result = handler.handleBusinessException(
                new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "库存不足"));
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().getCode()).isEqualTo(BaseErrorCode.INVALID_PARAMETER.getErrorCode());
        assertThat(result.getBody().getMessage()).isEqualTo("库存不足");
    }

    @Test
    void notLoginMapsToUnauthorized() {
        ResponseEntity<ApiResult<?>> result = handler.handleBusinessException(
                new InstanceScaleException(BaseErrorCode.USER_NOT_LOGIN));
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void unknownExceptionHidesInternalMessage() {
        ResponseEntity<ApiResult<String>> result = handler.handleException(new NullPointerException("secret-sql"));
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().getMessage()).isEqualTo("服务异常");
        assertThat(result.getBody().getMessage()).doesNotContain("secret-sql");
    }

    @Test
    void missingParameterReturnsName() {
        ApiResult<Void> result = handler.handleMissingParameter(
                new MissingServletRequestParameterException("userId", "String"));
        assertThat(result.getCode()).isEqualTo(BaseErrorCode.INVALID_PARAMETER.getErrorCode());
        assertThat(result.getMessage()).contains("userId");
    }

    @Test
    void unreadableBodyUnwrapsBusinessException() {
        InstanceScaleException cause = new InstanceScaleException("BIZ", "payload-invalid");
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException(
                "json", cause, new MockHttpInputMessage(new byte[0]));
        ResponseEntity<ApiResult<Void>> result = handler.handleHttpMessageNotReadable(ex);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().getCode()).isEqualTo("BIZ");
        assertThat(result.getBody().getMessage()).isEqualTo("payload-invalid");
    }

    @Test
    void duplicateKeyIsMappedToBusinessError() {
        RuntimeException duplicate = new RuntimeException("duplicate key value violates unique constraint");
        ResponseEntity<ApiResult<String>> result = handler.handleException(duplicate);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().getCode()).isEqualTo(BaseErrorCode.INVALID_PARAMETER.getErrorCode());
        assertThat(result.getBody().getMessage()).isEqualTo("数据已存在");
    }

    @Test
    void missingRouteReturnsNotFoundCode() {
        ApiResult<Void> result = handler.handleNotFound(
                new NoResourceFoundException(HttpMethod.GET, "/api/user/login", "api/user/login"));
        assertThat(result.getCode()).isEqualTo(BaseErrorCode.RESOURCE_NOT_FOUND.getErrorCode());
        assertThat(result.getMessage()).isEqualTo("接口不存在");
    }

    @Test
    void rateLimitExceededMapsToTooManyRequests() {
        ResponseEntity<ApiResult<String>> result = handler.handleException(
                new RateLimitExceededException("登录过于频繁，请稍后再试"));
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(result.getHeaders().getFirst("Retry-After")).isEqualTo("60");
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().getCode()).isEqualTo("RATE_LIMITED");
        assertThat(result.getBody().getMessage()).isEqualTo("登录过于频繁，请稍后再试");
    }

    static class RateLimitExceededException extends RuntimeException {
        RateLimitExceededException(String message) {
            super(message);
        }

        public long getRetryAfterSeconds() {
            return 60;
        }
    }

    @Test
    void unsupportedMediaTypeMapsTo415() {
        var result = handler.handleMediaTypeNotSupported(
                new org.springframework.web.HttpMediaTypeNotSupportedException("text/plain"));
        assertThat(result.getCode()).isEqualTo("UNSUPPORTED_MEDIA_TYPE");
        assertThat(result.getMessage()).isEqualTo("请求 Content-Type 不支持");
    }

    @Test
    void unreadableBodyHidesParserDetails() {
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException(
                "json", new IllegalArgumentException("Unexpected character"), new MockHttpInputMessage(new byte[0]));
        ResponseEntity<ApiResult<Void>> result = handler.handleHttpMessageNotReadable(ex);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().getCode()).isEqualTo(BaseErrorCode.INVALID_PARAMETER.getErrorCode());
        assertThat(result.getBody().getMessage()).isEqualTo("请求参数格式错误");
        assertThat(result.getBody().getMessage()).doesNotContain("Unexpected");
    }

    @Test
    void oversizedBodyMapsTo413() {
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException(
                "json",
                new com.instancescale.common.web.RequestBodyTooLargeException(1024),
                new MockHttpInputMessage(new byte[0]));
        ResponseEntity<ApiResult<Void>> result = handler.handleHttpMessageNotReadable(ex);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().getCode()).isEqualTo("PAYLOAD_TOO_LARGE");
    }
}
