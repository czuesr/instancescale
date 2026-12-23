package com.instancescale.alert.core.model;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 统一告警事件模型。
 * <p>
 * 封装来自不同监控系统（Prometheus/SkyWalking/应用内部）的告警信息，
 * 提供标准化的字段用于路由、格式化和去重。
 * </p>
 *
 * @author InstanceScale
 */
@Data
@Builder
public class AlertEvent {

    /** 告警来源（Prometheus/SkyWalking/应用内部） */
    private AlertSource source;
    /** 告警状态（FIRING/RESOLVED） */
    private AlertStatus status;
    /** 告警严重级别 */
    private AlertSeverity severity;
    /** 应用名称，用于路由匹配 */
    private String application;
    /** 告警规则名称 */
    private String alertName;
    /** 告警标题（展示用） */
    private String title;
    /** 告警详情/描述 */
    private String detail;
    /** 去重指纹，为空时自动生成 */
    private String fingerprint;

    /** 告警触发时间，默认当前时间 */
    @Builder.Default
    private Instant firedAt = Instant.now();

    /** 标签映射，存储额外的键值对信息 */
    @Builder.Default
    private Map<String, String> labels = new LinkedHashMap<>();

    /**
     * 获取去重指纹，为空时自动生成。
     * <p>
     * 自动生成格式：{@code source|application|alertName|status}
     * </p>
     *
     * @return 去重指纹字符串
     */
    public String fingerprintOrDefault() {
        if (fingerprint != null && !fingerprint.isBlank()) {
            return fingerprint;
        }
        return source + "|" + application + "|" + alertName + "|" + status;
    }
}
