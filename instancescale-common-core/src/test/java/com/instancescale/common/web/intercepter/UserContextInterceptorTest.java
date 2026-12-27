package com.instancescale.common.web.intercepter;

import com.instancescale.common.context.UserContext;
import com.instancescale.common.web.GatewayTokenHeaders;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class UserContextInterceptorTest {

    @AfterEach
    void tearDown() {
        UserContext.cleanUp();
    }

    @Test
    void blankTokenBindsUserWithoutGatewayHeader() throws Exception {
        UserContextInterceptor interceptor = new UserContextInterceptor("", true);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("userNo", "u1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(request, response, new Object())).isTrue();
        assertThat(UserContext.get().getUserNo()).isEqualTo("u1");
    }

    @Test
    void configuredTokenRejectsMissingHeader() throws Exception {
        UserContextInterceptor interceptor = new UserContextInterceptor("secret", true);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("userNo", "u1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(request, response, new Object())).isFalse();
        assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
        assertThat(UserContext.get()).isNull();
    }

    @Test
    void configuredTokenAcceptsPrimaryAndLegacyHeaders() throws Exception {
        UserContextInterceptor interceptor = new UserContextInterceptor("secret", true);

        MockHttpServletRequest primary = new MockHttpServletRequest();
        primary.addHeader("userNo", "u1");
        primary.addHeader(GatewayTokenHeaders.HEADER, "secret");
        assertThat(interceptor.preHandle(primary, new MockHttpServletResponse(), new Object())).isTrue();
        interceptor.afterCompletion(primary, new MockHttpServletResponse(), new Object(), null);

        MockHttpServletRequest legacy = new MockHttpServletRequest();
        legacy.addHeader("userNo", "u2");
        legacy.addHeader(GatewayTokenHeaders.LEGACY_HEADER, "secret");
        assertThat(interceptor.preHandle(legacy, new MockHttpServletResponse(), new Object())).isTrue();
        assertThat(UserContext.get().getUserNo()).isEqualTo("u2");
    }

    @Test
    void disabledHeaderBindingIgnoresUnsignedUserNo() throws Exception {
        UserContextInterceptor interceptor = new UserContextInterceptor("", false);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("userNo", "spoofed");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(request, response, new Object())).isTrue();
        assertThat(UserContext.get().getUserNo()).isNull();
    }

    @Test
    void disabledHeaderBindingIgnoresSpoofedIdentityHeaders() throws Exception {
        UserContextInterceptor interceptor = new UserContextInterceptor("", false);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("userNo", "spoofed");
        request.addHeader("userPhone", "13900000000");
        request.addHeader("userEmail", "attacker@example.com");
        request.addHeader("userNickname", "attacker");
        request.addHeader("token_id", "stolen-token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(request, response, new Object())).isTrue();
        assertThat(UserContext.get().getUserNo()).isNull();
        assertThat(UserContext.get().getPhone()).isNull();
        assertThat(UserContext.get().getEmail()).isNull();
        assertThat(UserContext.get().getNickname()).isNull();
        assertThat(UserContext.get().getTokenId()).isNull();
    }

    @Test
    void configuredTokenDoesNotReenableUnsignedUserNoWhenBindingDisabled() throws Exception {
        UserContextInterceptor interceptor = new UserContextInterceptor("secret", false);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("userNo", "spoofed");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(request, response, new Object())).isTrue();
        assertThat(UserContext.get().getUserNo()).isNull();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void publicRequestWithoutUserNoPassesEvenWhenTokenConfigured() throws Exception {
        UserContextInterceptor interceptor = new UserContextInterceptor("secret", true);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(request, response, new Object())).isTrue();
        assertThat(response.getStatus()).isEqualTo(200);
    }
}
