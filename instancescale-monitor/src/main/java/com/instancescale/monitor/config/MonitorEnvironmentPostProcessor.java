package com.instancescale.monitor.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 环境后处理器：自动补充 Actuator/Prometheus 默认配置。
 * <p>
 * Spring Boot 默认仅暴露 health 端点，本处理器在环境准备阶段：
 * <ol>
 *   <li>未配置 exposure.include 时默认暴露 health/info/prometheus</li>
 *   <li>启用 Prometheus 端点和导出器</li>
 *   <li>为所有指标添加 application 公共标签</li>
 * </ol>
 * 通过高优先级 PropertySource 注入，不覆盖用户已有的配置。
 * </p>
 *
 * @author InstanceScale
 */
public class MonitorEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    public static final String PROPERTY_SOURCE_NAME = "instancescaleMonitorDefaults";
    private static final String EXPOSURE_INCLUDE_KEY = "management.endpoints.web.exposure.include";

    /**
     * 后处理环境配置：合并 exposure.include 并设置 Prometheus 相关默认值。
     *
     * @param environment Spring 可配置环境
     * @param application Spring 应用实例
     */
    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Map<String, Object> overrides = new java.util.HashMap<>();

        String exposureInclude = environment.getProperty(EXPOSURE_INCLUDE_KEY, "");
        // 用户显式列出端点时保持原样，避免生产环境 health,info 被强制加上 prometheus。
        if (exposureInclude == null || exposureInclude.isBlank()) {
            overrides.put(EXPOSURE_INCLUDE_KEY, mergeExposureInclude(""));
        }

        putIfMissing(environment, overrides, "management.endpoint.prometheus.enabled", "true");
        // Boot 3.x 属性名（2.x 为 management.metrics.export.prometheus.enabled）
        putIfMissing(environment, overrides, "management.prometheus.metrics.export.enabled", "true");
        putIfMissing(environment, overrides, "management.metrics.tags.application",
                "${spring.application.name:unknown}");
        // HTTP p99 告警依赖 histogram bucket；未显式关闭时默认打开
        putIfMissing(environment, overrides,
                "management.metrics.distribution.percentiles-histogram.http.server.requests", "true");
        putIfMissing(environment, overrides,
                "management.metrics.distribution.percentiles.http.server.requests", "0.5,0.95,0.99");
        // 磁盘指标默认带本机路径标签，开箱关闭，避免 Prometheus 泄露部署目录
        putIfMissing(environment, overrides, "management.metrics.enable.disk", "false");

        if (!overrides.isEmpty()) {
            environment.getPropertySources().addFirst(new MapPropertySource(PROPERTY_SOURCE_NAME, overrides));
        }
    }

    /**
     * 在已有的 exposure.include 列表上确保包含常用端点。
     * <p>
     * 使用 LinkedHashSet 去重并保持插入顺序，
     * 始终包含 health、info、prometheus 三个端点。
     * </p>
     *
     * @param existing 已配置的端点列表（逗号分隔），可为 null 或空
     * @return 合并后的端点列表（逗号分隔）
     */
    static String mergeExposureInclude(String existing) {
        Set<String> endpoints = new LinkedHashSet<>();
        if (existing != null && !existing.isBlank()) {
            endpoints.addAll(Arrays.stream(existing.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList());
        }
        endpoints.add("health");
        endpoints.add("info");
        endpoints.add("prometheus");
        return String.join(",", endpoints);
    }

    /**
     * 如果环境中不包含指定属性，则添加到覆盖 Map 中。
     *
     * @param environment Spring 环境
     * @param overrides   覆盖属性 Map
     * @param key         属性键
     * @param value       属性值
     */
    private static void putIfMissing(ConfigurableEnvironment environment, Map<String, Object> overrides,
                                     String key, String value) {
        if (!environment.containsProperty(key)) {
            overrides.put(key, value);
        }
    }

    /**
     * 返回处理器执行顺序。
     * <p>
     * 必须晚于 ConfigDataEnvironmentPostProcessor（HIGHEST_PRECEDENCE + 10），
     * 否则读不到业务 application.yml 中已有的 management 配置，无法正确合并。
     * </p>
     *
     * @return {@link Ordered#LOWEST_PRECEDENCE}
     */
    @Override
    public int getOrder() {
        // 必须晚于 ConfigDataEnvironmentPostProcessor（HIGHEST_PRECEDENCE + 10），
        // 否则读不到业务 application.yml 中已有的 management 配置，无法正确合并。
        // 最晚执行
        return Ordered.LOWEST_PRECEDENCE;
    }
}
