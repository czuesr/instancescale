package com.instancescale.rocketmq.health;

import com.instancescale.rocketmq.template.localmessage.core.LocalMessageRepository;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

/**
 * 本地消息失败积压检查。有 FAILED 记录时标记 DOWN，便于发现未补偿消息。
 */
public class LocalMessageHealthIndicator implements HealthIndicator {

    private final LocalMessageRepository repository;

    public LocalMessageHealthIndicator(LocalMessageRepository repository) {
        this.repository = repository;
    }

    @Override
    public Health health() {
        try {
            long failed = repository.countFailed();
            Health.Builder builder = failed > 0 ? Health.down() : Health.up();
            return builder.withDetail("failed", failed).build();
        } catch (Exception ex) {
            return Health.down().withDetail("reason", ex.getMessage()).build();
        }
    }
}
