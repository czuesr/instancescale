package com.instancescale.monitor.metrics;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.metrics.micrometer.MicrometerMetricsTrackerFactory;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;

import javax.sql.DataSource;

/**
 * Hikari 指标补绑（仅在 HikariCP 存在于 classpath 时由配置类引用）。
 */
@Slf4j
final class HikariMetricsBinder {

    private HikariMetricsBinder() {
    }

    static void bindIfPossible(MeterRegistry meterRegistry, DataSource dataSource) {
        if (!(dataSource instanceof HikariDataSource hikari)) {
            log.debug("[instancescale-monitor] 未找到 HikariDataSource，跳过连接池指标");
            return;
        }
        if (hikari.getMetricsTrackerFactory() != null || hikari.getMetricRegistry() != null) {
            return;
        }
        try {
            hikari.setMetricsTrackerFactory(new MicrometerMetricsTrackerFactory(meterRegistry));
            log.info("[instancescale-monitor] 已为 HikariDataSource[{}] 绑定 Micrometer 连接池指标", hikari.getPoolName());
        } catch (IllegalStateException ex) {
            log.warn("[instancescale-monitor] HikariDataSource 已启动，无法补绑连接池指标: {}", ex.getMessage());
        }
    }
}
