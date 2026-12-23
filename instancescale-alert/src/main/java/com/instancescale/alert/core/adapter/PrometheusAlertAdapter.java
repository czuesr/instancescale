package com.instancescale.alert.core.adapter;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.instancescale.alert.core.model.AlertEvent;
import com.instancescale.alert.core.model.AlertSeverity;
import com.instancescale.alert.core.model.AlertSource;
import com.instancescale.alert.core.model.AlertStatus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Prometheus Alertmanager 告警适配器。
 * <p>
 * 将 Prometheus Alertmanager v4 格式的 Webhook JSON 转换为统一的 {@link AlertEvent} 列表。
 * </p>
 * <p>
 * 支持的字段映射：
 * <ul>
 *   <li>application: 从 labels.application/service/job 中获取</li>
 *   <li>alertName: 从 labels.alertname 获取</li>
 *   <li>severity: 从 labels.severity 获取</li>
 *   <li>title/detail: 从 annotations.summary/description 获取</li>
 * </ul>
 * </p>
 *
 * @author InstanceScale
 */
public class PrometheusAlertAdapter {

    /**
     * 将 Prometheus Alertmanager JSON 适配为告警事件列表。
     *
     * @param jsonBody Alertmanager 发送的原始 JSON 请求体
     * @return 告警事件列表，解析失败时返回空列表
     */
    public List<AlertEvent> adapt(String jsonBody) {
        JSONObject root = JSON.parseObject(jsonBody);
        if (root == null) {
            return List.of();
        }

        JSONArray alerts = root.getJSONArray("alerts");
        if (alerts == null || alerts.isEmpty()) {
            return List.of();
        }

        List<AlertEvent> events = new ArrayList<>();
        for (int i = 0; i < alerts.size(); i++) {
            JSONObject alert = alerts.getJSONObject(i);
            if (alert == null) {
                continue;
            }
            events.add(toEvent(alert));
        }
        return events;
    }

    private AlertEvent toEvent(JSONObject alert) {
        JSONObject labels = alert.getJSONObject("labels");
        JSONObject annotations = alert.getJSONObject("annotations");
        Map<String, String> labelMap = toMap(labels);

        String application = firstNonBlank(
                labelMap.get("application"),
                labelMap.get("service"),
                labelMap.get("job"),
                "unknown"
        );

        String alertName = labelMap.getOrDefault("alertname", "PrometheusAlert");
        String severity = labelMap.get("severity");
        String statusStr = alert.getString("status");
        AlertStatus status = "resolved".equalsIgnoreCase(statusStr) ? AlertStatus.RESOLVED : AlertStatus.FIRING;

        String summary = annotations != null ? annotations.getString("summary") : null;
        String description = annotations != null ? annotations.getString("description") : null;
        String title = summary != null ? summary : alertName;
        String detail = description != null ? description : "";

        Instant firedAt = parseInstant(alert.getString("startsAt"));

        return AlertEvent.builder()
                .source(AlertSource.PROMETHEUS)
                .status(status)
                .severity(AlertSeverity.fromString(severity))
                .application(application)
                .alertName(alertName)
                .title(title)
                .detail(detail)
                .fingerprint("prom|" + application + "|" + alertName + "|" + status)
                .firedAt(firedAt)
                .labels(labelMap)
                .build();
    }

    private static Map<String, String> toMap(JSONObject obj) {
        Map<String, String> map = new LinkedHashMap<>();
        if (obj == null) {
            return map;
        }
        for (String key : obj.keySet()) {
            map.put(key, obj.getString(key));
        }
        return map;
    }

    private static Instant parseInstant(String value) {
        if (value == null || value.isBlank() || "0001-01-01T00:00:00Z".equals(value)) {
            return Instant.now();
        }
        try {
            return Instant.parse(value);
        } catch (Exception ex) {
            return Instant.now();
        }
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return "unknown";
    }
}
