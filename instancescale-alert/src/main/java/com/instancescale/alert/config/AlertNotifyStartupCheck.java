package com.instancescale.alert.config;

import com.instancescale.alert.core.feishu.FeishuDeliveryMode;
import com.instancescale.alert.core.notify.AlertNotifyChannel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 告警通知配置启动检查。
 * <p>
 * 在应用就绪后检查告警通知配置的完整性，输出警告日志帮助快速定位配置问题。
 * 仅在 {@code instancescale.alert.gateway.enabled=true} 时激活。
 * </p>
 *
 * @author InstanceScale
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "instancescale.alert.gateway", name = "enabled", havingValue = "true")
public class AlertNotifyStartupCheck implements ApplicationListener<ApplicationReadyEvent> {

    /** 告警配置属性 */
    private final AlertProperties properties;

    /**
     * 构造函数。
     *
     * @param properties 告警配置属性
     */
    public AlertNotifyStartupCheck(AlertProperties properties) {
        this.properties = properties;
    }

    /**
     * 应用就绪事件处理：检查邮件或飞书通知配置。
     *
     * @param event Spring 应用就绪事件
     */
    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        AlertNotifyChannel channel = AlertNotifyChannel.from(properties.getChannel());
        if (channel == AlertNotifyChannel.EMAIL) {
            checkEmail(properties.getMail());
            return;
        }
        checkFeishu(properties.getFeishu());
    }

    private void checkEmail(AlertProperties.Mail mail) {
        if (!StringUtils.hasText(mail.getFrom())) {
            log.warn("[instancescale-alert] 邮件模式，请配置 instancescale.alert.mail.from");
        }
        if (!StringUtils.hasText(mail.getDefaultTo())) {
            log.warn("[instancescale-alert] 邮件模式，请配置 instancescale.alert.mail.default-to");
        } else {
            log.info("[instancescale-alert] 邮件告警已配置：to={}", mail.getDefaultTo());
        }
    }

    private void checkFeishu(AlertProperties.Feishu feishu) {
        FeishuDeliveryMode mode = FeishuDeliveryMode.from(feishu.getMode());
        if (mode == FeishuDeliveryMode.WEBHOOK) {
            if (!StringUtils.hasText(feishu.getDefaultWebhookUrl())) {
                log.warn("[instancescale-alert] 飞书 Webhook 未配置：instancescale.alert.feishu.default-webhook-url");
            } else {
                log.info("[instancescale-alert] 飞书 Webhook 已配置");
            }
            return;
        }

        AlertProperties.App app = feishu.getApp();
        if (!StringUtils.hasText(app.getAppId()) || !StringUtils.hasText(app.getAppSecret())) {
            log.warn("[instancescale-alert] 飞书应用模式，请配置 app-id / app-secret");
            return;
        }

        if (!StringUtils.hasText(feishu.getDefaultReceiveId())) {
            log.warn("[instancescale-alert] 飞书应用模式，请配置 default-receive-id");
            return;
        }

        log.info("[instancescale-alert] 飞书应用模式已配置");
    }
}
