package com.instancescale.alert.core.model;

/**
 * 告警严重级别枚举。
 *
 * @author InstanceScale
 */
public enum AlertSeverity {

    /** 信息级别 */
    INFO,
    /** 警告级别（默认） */
    WARNING,
    /** 严重级别 */
    CRITICAL;

    /**
     * 从字符串解析告警级别。
     *
     * @param value 级别字符串，"critical"/"error" 映射为 CRITICAL，"info" 映射为 INFO，其余为 WARNING
     * @return 告警级别枚举
     */
    public static AlertSeverity fromString(String value) {
        if (value == null || value.isBlank()) {
            return WARNING;
        }

        return switch (value.toLowerCase()) {
            case "critical", "error" -> CRITICAL;
            case "info" -> INFO;
            default -> WARNING;
        };
    }
}
