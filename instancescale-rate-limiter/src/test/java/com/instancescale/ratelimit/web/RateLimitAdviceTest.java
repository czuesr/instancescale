package com.instancescale.ratelimit.web;

import com.instancescale.model.api.response.ApiResult;
import com.instancescale.ratelimit.exception.RateLimitExceededException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitAdviceTest {

    private final RateLimitAdvice advice = new RateLimitAdvice();

    @Test
    void returns429WithRetryAfterHeader() {
        RateLimitExceededException ex = new RateLimitExceededException("chat:user1", 60, "手速太快");

        ResponseEntity<ApiResult<Void>> response = advice.handle(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(response.getHeaders().getFirst("Retry-After")).isEqualTo("60");
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo("RATE_LIMITED");
        assertThat(response.getBody().getMessage()).isEqualTo("手速太快");
        assertThat(response.getBody().getMessage()).doesNotContain("chat:user1");
    }

    @Test
    void usesDefaultMessageWhenNull() {
        RateLimitExceededException ex = new RateLimitExceededException("key", 30, null);

        ResponseEntity<ApiResult<Void>> response = advice.handle(ex);

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getMessage()).isEqualTo("请求过于频繁，请稍后再试");
    }
}
