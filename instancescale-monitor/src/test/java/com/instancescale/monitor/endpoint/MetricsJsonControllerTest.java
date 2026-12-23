package com.instancescale.monitor.endpoint;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MetricsJsonControllerTest {

    @Test
    void snapshotsRegisteredMeters() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        registry.counter("instancescale.test.events").increment(3);

        Map<String, Object> snapshot = new MetricsJsonController(registry).metricsJson();

        assertThat(snapshot.get("count")).isEqualTo(1);
        @SuppressWarnings("unchecked")
        Map<String, Double> values = (Map<String, Double>) snapshot.get("values");
        assertThat(values).containsEntry("instancescale.test.events", 3.0);
    }
}
