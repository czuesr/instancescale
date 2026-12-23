package com.instancescale.common.web;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class GatewayTokenHeadersTest {

    @Test
    void matchesPrimaryHeader() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(GatewayTokenHeaders.HEADER, "secret");
        assertThat(GatewayTokenHeaders.matches(request, "secret")).isTrue();
    }

    @Test
    void matchesLegacyHeader() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(GatewayTokenHeaders.LEGACY_HEADER, "secret");
        assertThat(GatewayTokenHeaders.matches(request, "secret")).isTrue();
    }

    @Test
    void rejectsMismatchAndNulls() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(GatewayTokenHeaders.HEADER, "other");
        assertThat(GatewayTokenHeaders.matches(request, "secret")).isFalse();
        assertThat(GatewayTokenHeaders.matches(null, "secret")).isFalse();
        assertThat(GatewayTokenHeaders.matches(request, null)).isFalse();
    }
}
