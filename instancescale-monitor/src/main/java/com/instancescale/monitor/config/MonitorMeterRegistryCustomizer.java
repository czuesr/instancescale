package com.instancescale.monitor.config;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.micrometer.metrics.autoconfigure.MeterRegistryCustomizer;

/**
 * MeterRegistry 公共标签定制器。
 * <p>
 * 为所有通过 Micrometer 注册的指标自动添加 application 和 framework 两个公共标签，
 * 便于在 Prometheus/Grafana 中按应用名和框架名进行筛选和聚合。
 * </p>
 *
 * @author InstanceScale
 */
public class MonitorMeterRegistryCustomizer implements MeterRegistryCustomizer<MeterRegistry> {

    /** 应用名称，取自 spring.application.name */
    private final String applicationName;
    /** 指标名前缀，同时作为 framework 标签值 */
    private final String metricsPrefix;

    /**
     * 构造函数。
     *
     * @param applicationName 应用名称
     * @param metricsPrefix   指标名前缀
     */
    public MonitorMeterRegistryCustomizer(String applicationName, String metricsPrefix) {
        this.applicationName = applicationName;
        this.metricsPrefix = metricsPrefix;
    }

    /**
     * 定制 MeterRegistry，添加公共标签。
     *
     * @param registry Micrometer 指标注册中心
     */
    @Override
    public void customize(MeterRegistry registry) {
        registry.config().commonTags("application", applicationName, "framework", metricsPrefix);
    }

    public String getMetricsPrefix() {
        return metricsPrefix;
    }
}
