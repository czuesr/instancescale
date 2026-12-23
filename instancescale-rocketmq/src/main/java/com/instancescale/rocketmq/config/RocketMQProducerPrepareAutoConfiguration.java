package com.instancescale.rocketmq.config;

import org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureBefore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.context.annotation.Role;


/**
 * RocketMQ 生产者预准备自动配置
 * <p>
 * 在 RocketMQ 官方自动配置之前，注册 {@link RocketMQProducerResourceConfigurer}
 * Bean 后处理器，确保生产者资源配置在 Bean 初始化阶段生效。
 * </p>
 *
 * <p>加载顺序：AutoConfigureBefore(RocketMQAutoConfiguration.class)，
 * 保证配置器在官方自动配置完成之前就位。</p>
 *
 * <p>条件装配：
 * <ul>
 *   <li>classpath 存在 RocketMQTemplate</li>
 *   <li>配置 instancescale.rocketmq.enabled=true（默认启用）</li>
 * </ul>
 * </p>
 */
@AutoConfiguration
@AutoConfigureBefore(RocketMQAutoConfiguration.class)
@ConditionalOnClass(RocketMQTemplate.class)
@ConditionalOnProperty(prefix = "instancescale.rocketmq", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RocketMQProducerPrepareAutoConfiguration {

    /**
     * 注册生产者资源配置器
     * <p>标记为 ROLE_INFRASTRUCTURE，确保优先于普通 Bean 初始化。</p>
     *
     * @param RocketMQPropertiesProvider 配置属性提供者
     * @return RocketMQProducerResourceConfigurer 实例
     */
    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    public static RocketMQProducerResourceConfigurer rocketMQProducerResourceConfigurer(ObjectProvider<RocketMQProperties> RocketMQPropertiesProvider) {
        return new RocketMQProducerResourceConfigurer(RocketMQPropertiesProvider);
    }
}