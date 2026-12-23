package com.instancescale.alert.config;

import com.instancescale.alert.core.adapter.PrometheusAlertAdapter;
import com.instancescale.alert.core.adapter.SkyWalkingAlertAdapter;
import com.instancescale.alert.core.config.AlertCoreConfig;
import com.instancescale.alert.core.feishu.FeishuAppMessageSender;
import com.instancescale.alert.core.feishu.FeishuDeliveryMode;
import com.instancescale.alert.core.mail.AlertEmailSender;
import com.instancescale.alert.core.notify.AlertNotifyChannel;
import com.instancescale.alert.core.routing.AlertDispatcher;
import com.instancescale.alert.web.PrometheusAlertWebhookController;
import com.instancescale.alert.web.SkyWalkingAlertWebhookController;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * 告警模块自动配置类。
 * <p>
 * 在 {@code instancescale.alert.enabled=true}（默认 true）时激活，
 * 自动注册以下组件：
 * <ul>
 *   <li>{@link AlertDispatcher} — 告警分发器（核心调度）</li>
 *   <li>{@link PrometheusAlertAdapter} — Prometheus 告警适配器</li>
 *   <li>{@link SkyWalkingAlertAdapter} — SkyWalking 告警适配器</li>
 * </ul>
 * 同时导入邮件和飞书相关的配置类以及 Webhook 接收控制器。
 * </p>
 *
 * @author InstanceScale
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "instancescale.alert", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(AlertProperties.class)
@Import({AlertMailSenderConfiguration.class, FeishuAppNotifyConfiguration.class,
        PrometheusAlertWebhookController.class, SkyWalkingAlertWebhookController.class})
public class AlertAutoConfiguration {

    /**
     * 创建告警分发器 Bean。
     * <p>
     * 根据配置的通知通道验证必要依赖：
     * <ul>
     *   <li>FEISHU + APP 模式需要 {@link FeishuAppMessageSender}</li>
     *   <li>EMAIL 模式需要 {@link AlertEmailSender}</li>
     * </ul>
     * </p>
     *
     * @param properties  告警配置属性
     * @param appSender   飞书 APP 发送器（可选）
     * @param emailSender 邮件发送器（可选）
     * @return {@link AlertDispatcher} 实例
     * @throws IllegalStateException 当必要依赖缺失时抛出
     */
    @Bean
    public AlertDispatcher alertDispatcher(AlertProperties properties,
                                           @Autowired(required = false) FeishuAppMessageSender appSender,
                                           @Autowired(required = false) AlertEmailSender emailSender) {
        AlertCoreConfig config = AlertCoreConfigFactory.from(properties);
        if (config.getChannel() == AlertNotifyChannel.FEISHU && config.getFeishu().getMode() == FeishuDeliveryMode.APP && appSender == null) {
            throw new IllegalStateException("instancescale.alert.channel=feishu and feishu.mode=app requires FeishuAppMessageSender");
        }
        if (config.getChannel() == AlertNotifyChannel.EMAIL && emailSender == null) {
            throw new IllegalStateException("instancescale.alert.channel=email requires JavaMailSender; add spring-boot-starter-mail and spring.mail.*");
        }
        return new AlertDispatcher(config, appSender, emailSender);
    }

    /**
     * 创建 Prometheus 告警适配器 Bean。
     *
     * @return {@link PrometheusAlertAdapter} 实例
     */
    @Bean
    public PrometheusAlertAdapter prometheusAlertAdapter() {
        return new PrometheusAlertAdapter();
    }

    /**
     * 创建 SkyWalking 告警适配器 Bean。
     *
     * @return {@link SkyWalkingAlertAdapter} 实例
     */
    @Bean
    public SkyWalkingAlertAdapter skyWalkingAlertAdapter() {
        return new SkyWalkingAlertAdapter();
    }
}
