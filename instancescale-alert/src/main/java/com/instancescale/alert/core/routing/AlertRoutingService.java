package com.instancescale.alert.core.routing;

import com.instancescale.alert.core.config.AlertCoreConfig;
import com.instancescale.alert.core.feishu.FeishuDeliveryMode;

/**
 * 飞书告警路由服务。
 * <p>
 * 根据应用名匹配路由规则，确定飞书消息的投递目标（APP 或 WEBHOOK）。
 * 支持精确匹配和通配符匹配（* 匹配所有，*.xxx 匹配后缀）。
 * </p>
 *
 * @author InstanceScale
 */
public class AlertRoutingService {

    /** 告警核心配置 */
    private final AlertCoreConfig config;
    /** 飞书投递模式 */
    private final FeishuDeliveryMode mode;

    /**
     * 构造函数。
     *
     * @param config 告警核心配置
     */
    public AlertRoutingService(AlertCoreConfig config) {
        this.config = config;
        this.mode = config.getFeishu().getMode();
    }

    /**
     * 根据应用名解析飞书投递目标。
     * <p>
     * 优先匹配路由规则，未匹配时使用默认配置。
     * </p>
     *
     * @param application 应用名
     * @return 飞书投递目标
     */
    public FeishuDeliveryTarget resolve(String application) {
        if (config.getRoutingRules() != null) {
            for (AlertCoreConfig.RoutingRule rule : config.getRoutingRules()) {
                if (matches(rule.getApplication(), application)) {
                    return toTarget(rule);
                }
            }
        }

        AlertCoreConfig.FeishuConfig feishu = config.getFeishu();
        if (mode == FeishuDeliveryMode.WEBHOOK) {
            return new FeishuDeliveryTarget(
                    FeishuDeliveryMode.WEBHOOK,
                    feishu.getDefaultWebhookUrl(),
                    feishu.getSecret(),
                    null,
                    null
            );
        }
        return new FeishuDeliveryTarget(
                FeishuDeliveryMode.APP,
                null,
                null,
                feishu.getDefaultReceiveId(),
                feishu.getReceiveIdType()
        );
    }

    /**
     * 将路由规则转换为飞书投递目标。
     *
     * @param rule 路由规则
     * @return 飞书投递目标
     */
    private FeishuDeliveryTarget toTarget(AlertCoreConfig.RoutingRule rule) {
        if (mode == FeishuDeliveryMode.WEBHOOK) {
            String secret = rule.getSecret() != null ? rule.getSecret() : config.getFeishu().getSecret();
            return new FeishuDeliveryTarget(
                    FeishuDeliveryMode.WEBHOOK,
                    rule.getWebhookUrl(),
                    secret,
                    null,
                    null
            );
        }

        String receiveId = rule.getReceiveId() != null ? rule.getReceiveId() : config.getFeishu().getDefaultReceiveId();
        String receiveIdType = rule.getReceiveIdType() != null ? rule.getReceiveIdType() : config.getFeishu().getReceiveIdType();
        return new FeishuDeliveryTarget(
                FeishuDeliveryMode.APP,
                null,
                null,
                receiveId,
                receiveIdType
        );
    }

    /**
     * 判断应用名是否匹配路由规则的模式。
     * <p>
     * 支持精确匹配和 * 通配符匹配（转换为正则表达式）。
     * </p>
     *
     * @param pattern     路由模式（如 "order-*"、"*"）
     * @param application 实际应用名
     * @return true 表示匹配
     */
    static boolean matches(String pattern, String application) {
        if (pattern == null || pattern.isBlank()) {
            return false;
        }
        String p = pattern.trim();
        if ("*".equals(p)) {
            return true;
        }
        String app = application == null ? "" : application.trim();
        if (p.contains("*")) {
            String regex = "^" + p.replace(".", "\\.").replace("*", ".*") + "$";
            return app.matches(regex);
        }
        return p.equalsIgnoreCase(app);
    }
}
