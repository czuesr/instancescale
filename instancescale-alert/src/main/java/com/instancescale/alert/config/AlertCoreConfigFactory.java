package com.instancescale.alert.config;

import com.instancescale.alert.core.config.AlertCoreConfig;
import com.instancescale.alert.core.feishu.FeishuDeliveryMode;
import com.instancescale.alert.core.notify.AlertNotifyChannel;

import java.util.stream.Collectors;

/**
 * 告警核心配置工厂。
 * <p>
 * 将 {@link AlertProperties} 转换为内部使用的 {@link AlertCoreConfig}，
 * 负责属性映射和默认值处理。
 * </p>
 *
 * @author InstanceScale
 */
public final class AlertCoreConfigFactory {

    /** 私有构造函数，防止工具类被实例化 */
    private AlertCoreConfigFactory() {
    }

    /**
     * 从 AlertProperties 构建 AlertCoreConfig。
     *
     * @param properties 告警配置属性
     * @return 填充好的 AlertCoreConfig 实例
     */
    public static AlertCoreConfig from(AlertProperties properties) {
        AlertCoreConfig config = new AlertCoreConfig();
        config.setEnabled(properties.isEnabled());
        config.setChannel(AlertNotifyChannel.from(properties.getChannel()));

        AlertCoreConfig.FeishuConfig feishu = config.getFeishu();
        feishu.setMode(FeishuDeliveryMode.from(properties.getFeishu().getMode()));
        feishu.setDefaultReceiveId(properties.getFeishu().getDefaultReceiveId());
        feishu.setReceiveIdType(properties.getFeishu().getReceiveIdType());
        feishu.setDefaultWebhookUrl(properties.getFeishu().getDefaultWebhookUrl());
        feishu.setSecret(properties.getFeishu().getSecret());

        AlertProperties.App app = properties.getFeishu().getApp();
        AlertCoreConfig.FeishuAppConfig appConfig = feishu.getApp();
        appConfig.setAppId(app.getAppId());
        appConfig.setAppSecret(app.getAppSecret());
        appConfig.setBaseUrl(app.getBaseUrl());

        AlertProperties.Mail mail = properties.getMail();
        AlertCoreConfig.MailConfig mailConfig = config.getMail();
        mailConfig.setFrom(mail.getFrom());
        mailConfig.setDefaultTo(mail.getDefaultTo());
        mailConfig.setSubjectPrefix(mail.getSubjectPrefix());
        mailConfig.setHost(mail.getHost());
        mailConfig.setPort(mail.getPort());
        mailConfig.setUsername(mail.getUsername());
        mailConfig.setPassword(mail.getPassword());
        mailConfig.setSsl(mail.isSsl());

        AlertCoreConfig.DedupConfig dedup = config.getDedup();
        dedup.setEnabled(properties.getDedup().isEnabled());
        dedup.setWindowSeconds(properties.getDedup().getWindowSeconds());

        if (properties.getRouting() != null) {
            config.setRoutingRules(properties.getRouting().stream().map(rule -> {
                AlertCoreConfig.RoutingRule r = new AlertCoreConfig.RoutingRule();
                r.setApplication(rule.getApplication());
                r.setReceiveId(rule.getReceiveId());
                r.setReceiveIdType(rule.getReceiveIdType());
                r.setWebhookUrl(rule.getWebhookUrl());
                r.setSecret(rule.getSecret());
                r.setTo(rule.getTo());
                return r;
            }).collect(Collectors.toList()));
        }
        return config;
    }
}
