package com.instancescale.rocketmq.health;

import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Status;

import static org.assertj.core.api.Assertions.assertThat;

class RocketMqHealthIndicatorTest {

    @Test
    void blankNameServerIsDown() {
        assertThat(new RocketMqHealthIndicator(" ").health().getStatus()).isEqualTo(Status.DOWN);
    }

    @Test
    void unreachableNameServerIsDown() {
        assertThat(new RocketMqHealthIndicator("127.0.0.1:1", 200).health().getStatus()).isEqualTo(Status.DOWN);
    }

    @Test
    void unreachableBrokerIsDown() {
        assertThat(new RocketMqHealthIndicator("127.0.0.1:1", "127.0.0.1:1", 200).health().getStatus())
                .isEqualTo(Status.DOWN);
    }
}
