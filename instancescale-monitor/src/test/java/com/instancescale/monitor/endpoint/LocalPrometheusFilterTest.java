package com.instancescale.monitor.endpoint;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LocalPrometheusFilterTest {

    @Test
    void allowsLoopbackAndPrivateSources() {
        assertThat(LocalPrometheusFilter.allowed("127.0.0.1")).isTrue();
        assertThat(LocalPrometheusFilter.allowed("::1")).isTrue();
        assertThat(LocalPrometheusFilter.allowed("172.18.0.1")).isTrue();
        assertThat(LocalPrometheusFilter.allowed("192.168.1.8")).isTrue();
    }

    @Test
    void rejectsPublicSources() {
        assertThat(LocalPrometheusFilter.allowed("8.8.8.8")).isFalse();
        assertThat(LocalPrometheusFilter.allowed("")).isFalse();
    }
}
