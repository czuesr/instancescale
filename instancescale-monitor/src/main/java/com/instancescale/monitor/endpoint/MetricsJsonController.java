package com.instancescale.monitor.endpoint;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Statistic;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 指标 JSON 端点控制器。
 * <p>
 * 提供 GET /metrics/json 接口，将所有 Micrometer 指标以 JSON 格式返回，
 * 便于调试和快速查看当前应用的指标数据。
 * 默认开启；{@code instancescale.monitor.api.enabled=false} 时关闭。
 * </p>
 *
 * @author InstanceScale
 */
@RestController
@ConditionalOnWebApplication
@ConditionalOnClass({PrometheusMeterRegistry.class, RestController.class})
@ConditionalOnProperty(prefix = "instancescale.monitor.api", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MetricsJsonController {

    /** Micrometer 指标注册中心 */
    private final MeterRegistry meterRegistry;

    /**
     * 构造函数。
     *
     * @param meterRegistry Micrometer 指标注册中心
     */
    public MetricsJsonController(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    /**
     * 获取所有指标的 JSON 快照。
     *
     * @return 包含指标数量和指标值的 Map
     */
    @GetMapping("${instancescale.monitor.api.path:/metrics/json}")
    public Map<String, Object> metricsJson() {
        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, Double> values = new LinkedHashMap<>();
        for (Meter meter : meterRegistry.getMeters()) {
            meter.measure().forEach(measurement -> {
                if (measurement.getStatistic() == Statistic.VALUE
                        || measurement.getStatistic() == Statistic.COUNT
                        || measurement.getStatistic() == Statistic.TOTAL) {

                    String key = meter.getId().getName();
                    if (!meter.getId().getTags().isEmpty()) {
                        key = key + meter.getId().getTags().toString();
                    }
                    values.put(key, measurement.getValue());
                }
            });
        }
        result.put("count", values.size());
        result.put("values", values);
        return result;
    }
}
