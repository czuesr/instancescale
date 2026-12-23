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
 * SkyWalking OAP Webhook 告警适配器。
 * <p>
 * 将 SkyWalking OAP 发出的告警 JSON（支持数组和对象两种格式）转换为统一的 {@link AlertEvent} 列表。
 * </p>
 *
 * @author InstanceScale
 */
public class SkyWalkingAlertAdapter {

    /**
     * 将 SkyWalking OAP 告警 JSON 适配为告警事件列表。
     * <p>
     * 支持两种输入格式：
     * <ul>
     *   <li>JSON 数组：直接解析</li>
     *   <li>JSON 对象：尝试读取 "alarms" 字段，或将其作为单条告警解析</li>
     * </ul>
     * </p>
     *
     * @param jsonBody SkyWalking OAP 发送的原始 JSON 请求体
     * @return 告警事件列表，解析失败时返回空列表
     */
    public List<AlertEvent> adapt(String jsonBody) {
        if (jsonBody == null || jsonBody.isBlank()) {
            return List.of();
        }

        JSONArray array;
        String trimmed = jsonBody.trim();
        if (trimmed.startsWith("[")) {
            array = JSON.parseArray(trimmed);
        } else {
            JSONObject obj = JSON.parseObject(trimmed);
            if (obj == null) {
                return List.of();
            }
            array = obj.getJSONArray("alarms");
            if (array == null) {
                array = new JSONArray();
                array.add(obj);
            }
        }

        List<AlertEvent> events = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            JSONObject item = array.getJSONObject(i);
            if (item != null) {
                events.add(toEvent(item));
            }
        }
        return events;
    }

    private AlertEvent toEvent(JSONObject alarm) {
        String name = alarm.getString("name");
        String scope = alarm.getString("scope");
        String ruleName = alarm.getString("ruleName");
        String message = alarm.getString("alarmMessage");
        long startTime = alarm.getLongValue("startTime");

        String application = name != null && !name.isBlank() ? name : "unknown";
        String alertName = ruleName != null ? ruleName : "SkyWalkingAlarm";

        Map<String, String> labels = new LinkedHashMap<>();
        if (scope != null) {
            labels.put("scope", scope);
        }
        if (ruleName != null) {
            labels.put("rule", ruleName);
        }

        String title = "[" + nullToDash(scope) + "] " + application + " - " + alertName;
        Instant firedAt = startTime > 0 ? Instant.ofEpochMilli(startTime) : Instant.now();

        return AlertEvent.builder()
                .source(AlertSource.SKYWALKING)
                .status(AlertStatus.FIRING)
                .severity(AlertSeverity.WARNING)
                .application(application)
                .alertName(alertName)
                .title(title)
                .detail(message != null ? message : "")
                .fingerprint("sw|" + application + "|" + alertName + "|" + scope)
                .firedAt(firedAt)
                .labels(labels)
                .build();
    }

    private static String nullToDash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }
}
