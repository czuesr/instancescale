package com.instancescale.monitor.health;

import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ProbeHealthIndicatorTest {

    @Test
    void allUp_overallUpWithChildren() {
        ProbeHealthIndicator indicator = new ProbeHealthIndicator(List.of(
                probe("redis", Health.up().build()),
                probe("aiModel", Health.up().withDetail("model", "qwen").build())
        ));

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsKeys("redis", "aiModel");
    }

    @Test
    void anyDown_overallDownWithDetails() {
        ProbeHealthIndicator indicator = new ProbeHealthIndicator(List.of(
                probe("redis", Health.up().build()),
                probe("vectorStore", Health.down().withDetail("reason", "connection refused").build())
        ));

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        @SuppressWarnings("unchecked")
        Health child = (Health) ((java.util.Map<String, Object>) health.getDetails()).get("vectorStore");
        assertThat(child.getStatus()).isEqualTo(Status.DOWN);
        assertThat(child.getDetails()).containsEntry("reason", "connection refused");
    }

    @Test
    void probeThrows_isolatedToDownChild() {
        ProbeHealthIndicator indicator = new ProbeHealthIndicator(List.of(
                probe("redis", Health.up().build()),
                new HealthProbe() {
                    @Override
                    public String getName() {
                        return "bad";
                    }

                    @Override
                    public Health probe() {
                        throw new IllegalStateException("timeout");
                    }
                }
        ));

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        @SuppressWarnings("unchecked")
        Health child = (Health) ((java.util.Map<String, Object>) health.getDetails()).get("bad");
        assertThat(child.getStatus()).isEqualTo(Status.DOWN);
    }

    @Test
    void nullProbeResult_treatedAsUnknown() {
        ProbeHealthIndicator indicator = new ProbeHealthIndicator(List.of(
                new HealthProbe() {
                    @Override
                    public String getName() {
                        return "nullable";
                    }

                    @Override
                    public Health probe() {
                        return null;
                    }
                }
        ));

        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    }

    @Test
    void noProbes_reportsUp() {
        ProbeHealthIndicator indicator = new ProbeHealthIndicator(List.of());
        assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
    }

    private HealthProbe probe(String name, Health health) {
        return new HealthProbe() {
            @Override
            public String getName() {
                return name;
            }

            @Override
            public Health probe() {
                return health;
            }
        };
    }
}