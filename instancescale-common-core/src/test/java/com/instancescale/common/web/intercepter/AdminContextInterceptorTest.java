package com.instancescale.common.web.intercepter;

import com.instancescale.common.context.AdminContext;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class AdminContextInterceptorTest {

    @AfterEach
    void tearDown() {
        AdminContext.cleanUp();
    }

    @Test
    void configuredTokenRejectsAdminIdentityWithoutGatewayHeader() throws Exception {
        AdminContextInterceptor interceptor = new AdminContextInterceptor("secret", true);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("userNo", "admin1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(request, response, new Object())).isFalse();
        assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
        assertThat(AdminContext.get()).isNull();
    }

    @Test
    void blankTokenDoesNotBindUnsignedAdminIdentityWhenHeaderBindingDisabled() throws Exception {
        AdminContextInterceptor interceptor = new AdminContextInterceptor("");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("userNo", "admin1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(request, response, new Object())).isTrue();
        assertThat(AdminContext.get().getUserNo()).isNull();
    }

    @Test
    void configuredTokenDoesNotBindAdminIdentityWhenHeaderBindingDisabled() throws Exception {
        AdminContextInterceptor interceptor = new AdminContextInterceptor("secret", false);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("userNo", "admin1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(request, response, new Object())).isTrue();
        assertThat(AdminContext.get().getUserNo()).isNull();
    }

    @Test
    void bindingEnabledAcceptsMatchingGatewayToken() throws Exception {
        AdminContextInterceptor interceptor = new AdminContextInterceptor("secret", true);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("userNo", "admin1");
        request.addHeader(AdminContextInterceptor.GATEWAY_TOKEN_HEADER, "secret");

        assertThat(interceptor.preHandle(request, new MockHttpServletResponse(), new Object())).isTrue();
        assertThat(AdminContext.get().getUserNo()).isEqualTo("admin1");
    }
}
