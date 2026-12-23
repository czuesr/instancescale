package com.instancescale.common.web.intercepter;

import com.instancescale.common.annotation.RequireUserLogin;
import com.instancescale.common.context.UserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import static org.assertj.core.api.Assertions.assertThat;

class RequireUserLoginInterceptorTest {

    @AfterEach
    void tearDown() {
        UserContext.cleanUp();
    }

    @Test
    void rejectsAnonymousProtectedHandler() throws Exception {
        RequireUserLoginInterceptor interceptor = new RequireUserLoginInterceptor();
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = new HandlerMethod(new DemoController(), DemoController.class.getMethod("secure"));

        assertThat(interceptor.preHandle(new MockHttpServletRequest(), response, handler)).isFalse();
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("USER_NOT_LOGIN");
    }

    @Test
    void allowsLoggedInUser() throws Exception {
        UserContext context = new UserContext();
        context.setUserNo("U1");
        UserContext.set(context);
        RequireUserLoginInterceptor interceptor = new RequireUserLoginInterceptor();
        HandlerMethod handler = new HandlerMethod(new DemoController(), DemoController.class.getMethod("secure"));

        assertThat(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), handler)).isTrue();
    }

    static class DemoController {
        @RequireUserLogin
        public void secure() {
        }
    }
}
