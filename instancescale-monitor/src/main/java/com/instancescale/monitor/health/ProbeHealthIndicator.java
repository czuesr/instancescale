package com.instancescale.monitor.health;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.contributor.Status;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 聚合所有 {@link HealthProbe} 的复合健康指示器。
 * <p>
 * 任一探测 DOWN 则整体 DOWN，并保留各子节点明细；
 * 探测抛出异常时按 DOWN + 异常信息记录，不会影响其他子探测结果。
 * </p>
 *
 * @author InstanceScale
 */
@Slf4j
public class ProbeHealthIndicator implements HealthIndicator {

    /** 所有注册的健康探测器列表 */
    private final List<HealthProbe> probes;

    /**
     * 构造函数。
     *
     * @param probes 健康探测器列表，由 Spring 自动注入
     */
    public ProbeHealthIndicator(List<HealthProbe> probes) {
        this.probes = probes;
    }

    /**
     * 执行健康检查，聚合所有探测器的结果。
     *
     * @return 聚合后的健康状态，任一探测 DOWN 则整体 DOWN
     */
    @Override
    public Health health() {
        if (probes.isEmpty()) {
            return Health.up().withDetail("probes", "none-registered").build();
        }
        Map<String, Health> children = new LinkedHashMap<>();
        boolean allUp = true;
        for (HealthProbe probe : probes) {
            Health child;
            try {
                child = probe.probe();
            } catch (Exception e) {
                log.warn("[instancescale-monitor] HealthProbe[{}] probe failed: {}", probe.getName(), e.getMessage());
                child = Health.down().withDetail("error", e.getClass().getSimpleName() + ": " + e.getMessage()).build();
            }
            if (child == null) {
                child = Health.unknown().withDetail("reason", "probe returned null").build();
            }
            if (child.getStatus() != Status.UP) {
                allUp = false;
            }
            children.put(probe.getName(), child);
        }
        Health.Builder builder = allUp ? Health.up() : Health.down();
        builder.withDetails(children);
        return builder.build();
    }
}