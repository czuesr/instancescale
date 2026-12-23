package com.instancescale.alert.core.routing;

import com.instancescale.alert.core.feishu.FeishuDeliveryMode;

/**
 * 飞书投递目标记录。
 * <p>
 * 封装飞书消息投递所需的目标信息，根据投递模式（APP/WEBHOOK）包含不同的字段。
 * </p>
 *
 * @param mode         投递模式
 * @param webhookUrl   Webhook URL（WEBHOOK 模式）
 * @param webhookSecret 签名密钥（WEBHOOK 模式）
 * @param receiveId    接收者 ID（APP 模式）
 * @param receiveIdType 接收者 ID 类型（APP 模式）
 * @author InstanceScale
 */
public record FeishuDeliveryTarget(
        FeishuDeliveryMode mode,
        String webhookUrl,
        String webhookSecret,
        String receiveId,
        String receiveIdType
) {

    /**
     * 判断该投递目标是否已正确配置。
     *
     * @return true 表示配置有效，可以投递
     */
    public boolean isConfigured() {
        if (mode == FeishuDeliveryMode.WEBHOOK) {
            return webhookUrl != null && !webhookUrl.isBlank();
        }
        return receiveId != null && !receiveId.isBlank();
    }

    /**
     * 生成去重键，用于按投递目标分组告警。
     *
     * @return 去重键字符串
     */
    public String dedupKey() {
        if (mode == FeishuDeliveryMode.WEBHOOK) {
            return "webhook:" + webhookUrl + "|" + (webhookSecret != null ? webhookSecret : "");
        }
        return "app:" + receiveIdType + "|" + receiveId;
    }
}
