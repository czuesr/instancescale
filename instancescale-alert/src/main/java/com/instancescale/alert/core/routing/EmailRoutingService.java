package com.instancescale.alert.core.routing;

import com.instancescale.alert.core.config.AlertCoreConfig;

/**
 * 邮件路由服务。
 * <p>
 * 根据应用名匹配路由规则，确定告警邮件的收件人。
 * 支持精确匹配和通配符匹配（* 匹配所有）。
 * </p>
 *
 * @author InstanceScale
 */
public class EmailRoutingService {

    /** 告警核心配置 */
    private final AlertCoreConfig config;

    /**
     * 构造函数。
     *
     * @param config 告警核心配置
     */
    public EmailRoutingService(AlertCoreConfig config) {
        this.config = config;
    }

    /**
     * 根据应用名解析邮件投递目标。
     * <p>
     * 优先匹配路由规则，未匹配时使用默认收件人。
     * </p>
     *
     * @param application 应用名
     * @return 邮件投递目标
     */
    public EmailDeliveryTarget resolve(String application) {
        if (config.getRoutingRules() != null) {
            for (AlertCoreConfig.RoutingRule rule : config.getRoutingRules()) {
                if (AlertRoutingService.matches(rule.getApplication(), application)) {
                    String to = rule.getTo() != null ? rule.getTo() : config.getMail().getDefaultTo();
                    return new EmailDeliveryTarget(to);
                }
            }
        }
        return new EmailDeliveryTarget(config.getMail().getDefaultTo());
    }
}
