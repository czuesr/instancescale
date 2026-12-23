package com.instancescale.monitor.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

class MonitorEnvironmentPostProcessorTest {

    @Test
    void fillsPrometheusDefaultsAndHttpHistogram() {
        MockEnvironment environment = new MockEnvironment();
        new MonitorEnvironmentPostProcessor().postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("management.endpoints.web.exposure.include"))
                .contains("health", "info", "prometheus")
                .doesNotContain("metrics");
        assertThat(environment.getProperty("management.endpoint.prometheus.enabled")).isEqualTo("true");
        assertThat(environment.getProperty("management.prometheus.metrics.export.enabled")).isEqualTo("true");
        assertThat(environment.getProperty("management.metrics.distribution.percentiles-histogram.http.server.requests"))
                .isEqualTo("true");
        assertThat(environment.getProperty("management.metrics.enable.disk")).isEqualTo("false");
    }

    @Test
    void defaultExposureIncludesPrometheusWhenUnset() {
        assertThat(MonitorEnvironmentPostProcessor.mergeExposureInclude(""))
                .isEqualTo("health,info,prometheus");
    }

    @Test
    void honorsExplicitExposureInclude() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("management.endpoints.web.exposure.include", "health,info");
        new MonitorEnvironmentPostProcessor().postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("management.endpoints.web.exposure.include"))
                .isEqualTo("health,info");
    }

    @Test
    void doesNotOverrideExplicitHistogramSetting() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("management.metrics.distribution.percentiles-histogram.http.server.requests", "false");
        new MonitorEnvironmentPostProcessor().postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("management.metrics.distribution.percentiles-histogram.http.server.requests"))
                .isEqualTo("false");
    }
}
