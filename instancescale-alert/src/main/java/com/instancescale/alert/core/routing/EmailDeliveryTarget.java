package com.instancescale.alert.core.routing;

/**
 * 邮件投递目标记录。
 *
 * @param to 收件人地址
 * @author InstanceScale
 */
public record EmailDeliveryTarget(String to) {

    /**
     * 判断该投递目标是否已正确配置。
     *
     * @return true 表示配置有效
     */
    public boolean isConfigured() {
        return to != null && !to.isBlank();
    }

    /**
     * 生成去重键。
     *
     * @return 去重键字符串，格式为 "email:{to}"
     */
    public String dedupKey() {
        return "email:" + to;
    }
}
