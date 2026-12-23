package com.instancescale.alert.core.feishu;

/**
 * 飞书消息投递模式枚举。
 *
 * @author InstanceScale
 */
public enum FeishuDeliveryMode {

    /** 飞书开放平台应用模式（通过 APP 发送，需配置 appId/appSecret） */
    APP,
    /** 飞书自定义机器人 Webhook 模式（通过 Webhook URL 发送） */
    WEBHOOK;

    /**
     * 从字符串解析投递模式。
     *
     * @param value 模式字符串，"webhook" 时不区分大小写匹配 WEBHOOK，其余均返回 APP
     * @return 投递模式枚举
     */
    public static FeishuDeliveryMode from(String value) {
        if (value == null || value.isBlank()) {
            return APP;
        }
        return "webhook".equalsIgnoreCase(value.trim()) ? WEBHOOK : APP;
    }
}
