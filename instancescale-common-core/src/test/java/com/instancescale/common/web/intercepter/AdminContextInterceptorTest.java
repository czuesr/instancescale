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
        AdminContextInterceptor interceptor = new AdminContextInterceptor("secret");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("userNo", "admin1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(request, response, new Object())).isFalse();
        assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
        assertThat(AdminContext.get()).isNull();
    }
}
