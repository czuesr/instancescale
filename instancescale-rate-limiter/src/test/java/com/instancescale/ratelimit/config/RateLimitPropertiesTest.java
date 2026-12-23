package com.instancescale.ratelimit.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitPropertiesTest {

    @Test
    void defaultsToRedisSlidingWindow() {
        RateLimitProperties properties = new RateLimitProperties();
        assertThat(properties.isEnabled()).isTrue();
        assertThat(properties.getMode()).isEqualTo(RateLimitProperties.LimitMode.REDIS);
        assertThat(properties.getAlgorithm()).isEqualTo(RateLimitProperties.Algorithm.SLIDING);
        assertThat(properties.isFailOpen()).isFalse();
    }

    @Test
    void acceptsLowerCaseModeAndAlgorithm() {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setMode("memory");
        properties.setAlgorithm("fixed");
        assertThat(properties.getMode()).isEqualTo(RateLimitProperties.LimitMode.MEMORY);
        assertThat(properties.getAlgorithm()).isEqualTo(RateLimitProperties.Algorithm.FIXED);
    }
}
