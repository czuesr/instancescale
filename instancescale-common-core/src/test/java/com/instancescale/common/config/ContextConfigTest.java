package com.instancescale.common.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ContextConfigTest {

    @Test
    void prodProfileRequiresGatewayToken() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        assertThatThrownBy(() -> new ContextConfig(" ", true, environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("gateway-token");
    }

    @Test
    void prodProfileAcceptsConfiguredToken() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        assertThatCode(() -> new ContextConfig("secret", true, environment)).doesNotThrowAnyException();
    }

    @Test
    void devProfileAllowsBlankToken() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("dev");
        assertThatCode(() -> new ContextConfig("", environment)).doesNotThrowAnyException();
    }

    @Test
    void prodProfileAllowsBlankGatewayWhenUserNoHeaderDisabled() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        assertThatCode(() -> new ContextConfig("", false, environment)).doesNotThrowAnyException();
    }
}
