package com.instancescale.alert.config;

import com.instancescale.alert.core.config.AlertCoreConfig;
import com.instancescale.alert.core.feishu.FeishuAppMessageSender;
import com.instancescale.alert.core.feishu.FeishuAppTokenProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 飞书应用模式通知配置。
 * <p>
 * 当 {@code instancescale.alert.channel=feishu} 且 {@code instancescale.alert.feishu.mode=app} 时激活，
 * 注册 {@link FeishuAppTokenProvider} 和 {@link FeishuAppMessageSender} Bean。
 * </p>
 *
 * @author InstanceScale
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "instancescale.alert", name = "channel", havingValue = "feishu", matchIfMissing = false)
@EnableConfigurationProperties(AlertProperties.class)
public class FeishuAppNotifyConfiguration {

    /**
     * 飞书 APP 模式内部配置类。
     * <p>
     * 仅在 {@code instancescale.alert.feishu.mode=app} 时激活。
     * </p>
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "instancescale.alert.feishu", name = "mode", havingValue = "app", matchIfMissing = false)
    static class AppModeBeans {

        /**
         * 创建飞书 Token 提供者 Bean。
         *
         * @param properties 告警配置属性
         * @return {@link FeishuAppTokenProvider} 实例
         */
        @Bean
        public FeishuAppTokenProvider feishuAppTokenProvider(AlertProperties properties) {
            AlertCoreConfig config = AlertCoreConfigFactory.from(properties);
            return new FeishuAppTokenProvider(config.getFeishu().getApp());
        }

        /**
         * 创建飞书 APP 消息发送器 Bean。
         *
         * @param properties   告警配置属性
         * @param tokenProvider Token 提供者
         * @return {@link FeishuAppMessageSender} 实例
         */
        @Bean
        public FeishuAppMessageSender feishuAppMessageSender(AlertProperties properties, FeishuAppTokenProvider tokenProvider) {
            AlertCoreConfig config = AlertCoreConfigFactory.from(properties);
            return new FeishuAppMessageSender(config.getFeishu().getApp(), tokenProvider);
        }
    }
}
