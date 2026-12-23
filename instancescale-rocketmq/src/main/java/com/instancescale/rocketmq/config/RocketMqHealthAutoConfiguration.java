package com.instancescale.rocketmq.config;

import com.instancescale.rocketmq.health.LocalMessageHealthIndicator;
import com.instancescale.rocketmq.health.RocketMqHealthIndicator;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;

/**
 * 在存在 Actuator 时注册 RocketMQ NameServer 健康检查。
 */
@AutoConfiguration
@ConditionalOnClass(HealthIndicator.class)
@ConditionalOnProperty(prefix = "instancescale.rocketmq", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RocketMqHealthAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(name = "rocketMqHealthIndicator")
    public RocketMqHealthIndicator rocketMqHealthIndicator(
            @Value("${rocketmq.name-server:}") String nameServer,
            @Value("${instancescale.rocketmq.health.broker:}") String broker) {
        return new RocketMqHealthIndicator(nameServer, broker);
    }

    @Bean
    @ConditionalOnBean(LocalMessageRepository.class)
    @ConditionalOnMissingBean(name = "localMessageHealthIndicator")
    public LocalMessageHealthIndicator localMessageHealthIndicator(LocalMessageRepository repository) {
        return new LocalMessageHealthIndicator(repository);
    }
}
