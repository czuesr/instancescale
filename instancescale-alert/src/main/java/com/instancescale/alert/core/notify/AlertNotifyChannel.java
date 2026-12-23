package com.instancescale.alert.core.notify;

/**
 * 告警通知通道枚举。
 *
 * @author InstanceScale
 */
public enum AlertNotifyChannel {

    /** 飞书通知（支持 APP 和 Webhook 两种模式） */
    FEISHU,
    /** 邮件通知（SMTP） */
    EMAIL;

    /**
     * 从字符串解析通知通道。
     *
     * @param value 通道字符串，"email" 时不区分大小写匹配 EMAIL，其余均返回 FEISHU
     * @return 通知通道枚举
     */
    public static AlertNotifyChannel from(String value) {
        if (value == null || value.isBlank()) {
            return FEISHU;
        }
        return "email".equalsIgnoreCase(value.trim()) ? EMAIL : FEISHU;
    }
}
