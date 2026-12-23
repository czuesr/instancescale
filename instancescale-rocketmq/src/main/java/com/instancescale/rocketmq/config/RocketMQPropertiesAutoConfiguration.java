package com.instancescale.rocketmq.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RocketMQ 属性自动配置
 * <p>
 * 启用 {@link RocketMQProperties} 的配置绑定，并在应用启动完成后打印当前配置快照。
 * 便于运维排查配置是否正确加载。
 * </p>
 *
 * <p>加载顺序：
 * <ul>
 *   <li>before: RocketMQProducerPrepareAutoConfiguration（先加载配置，再初始化生产者）</li>
 *   <li>afterName: NacosConfigAutoConfiguration（确保 Nacos 配置优先加载）</li>
 * </ul>
 * </p>
 */
@Slf4j
@EnableConfigurationProperties(RocketMQProperties.class)
@AutoConfiguration(
        before = RocketMQProducerPrepareAutoConfiguration.class,
        afterName = "com.alibaba.cloud.nacos.NacosConfigAutoConfiguration"
)
public class RocketMQPropertiesAutoConfiguration {

    /**
     * 应用启动完成后打印 RocketMQ 配置快照
     * <p>通过 ApplicationReadyEvent 监听，确保所有配置已加载完毕后输出日志。</p>
     *
     * @param instancescaleRocketMQProperties 配置属性提供者
     * @return ApplicationListener 实例
     */
    @Bean
    public ApplicationListener<ApplicationReadyEvent> instancescaleRocketMQPropertiesSnapshotLogger(
            ObjectProvider<RocketMQProperties> instancescaleRocketMQProperties) {
        return event -> {
            RocketMQProperties p = instancescaleRocketMQProperties.getObject();
            log.debug("[instancescale.rocketmq] instancescaleRocketMQProperties startup snapshot: {}", p);
        };
    }
}