package com.instancescale.template.auth;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class LoginTokenInterceptorTest {

    @Test
    void prefersBearerToken() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer abc123");
        request.addHeader("token_id", "from-feign");
        assertThat(LoginTokenInterceptor.resolveToken(request)).isEqualTo("abc123");
    }

    @Test
    void ignoresLegacyTokenHeaders() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("token_id", "feign-token");
        request.addHeader("token", "legacy");
        assertThat(LoginTokenInterceptor.resolveToken(request)).isNull();
    }
}
