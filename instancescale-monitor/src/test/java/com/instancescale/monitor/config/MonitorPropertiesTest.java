package com.instancescale.monitor.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MonitorPropertiesTest {

    @Test
    void jsonApiIsEnabledByDefaultForLocalDevelopment() {
        MonitorProperties properties = new MonitorProperties();
        assertThat(properties.isEnabled()).isTrue();
        assertThat(properties.getApi().isEnabled()).isTrue();
        assertThat(properties.getApi().getPath()).isEqualTo("/metrics/json");
    }
}
