package com.instancescale.a2a.config;

import com.alibaba.nacos.api.naming.NamingService;
import com.instancescale.a2a.nacos.A2aNacosRegistrar;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * A2A 的 Nacos 注册。单独成类，避免没引入 nacos-client 时加载 NamingService。
 */
@AutoConfiguration(after = A2aAutoConfiguration.class)
@ConditionalOnClass(NamingService.class)
@ConditionalOnProperty(prefix = "instancescale.ai.a2a", name = "enabled", havingValue = "true", matchIfMissing = true)
public class A2aNacosAutoConfiguration {

    @Bean
    @ConditionalOnProperty(prefix = "instancescale.ai.a2a.nacos", name = "enabled", havingValue = "true")
    @ConditionalOnMissingBean
    public A2aNacosRegistrar a2aNacosRegistrar(A2aProperties properties) {
        return new A2aNacosRegistrar(properties);
    }
}
