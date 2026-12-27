package com.instancescale.a2a.client.config;

import com.alibaba.nacos.api.naming.NamingService;
import com.instancescale.a2a.client.nacos.GatewayNacosDiscovery;
import com.instancescale.a2a.client.registry.AgentRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * AI Gateway 的 Nacos 发现。单独成类，避免没引入 nacos-client 时加载 NamingService。
 */
@AutoConfiguration(after = GatewayAutoConfiguration.class)
@ConditionalOnClass(NamingService.class)
@ConditionalOnProperty(prefix = "instancescale.ai.gateway", name = "enabled", havingValue = "true", matchIfMissing = true)
public class GatewayNacosAutoConfiguration {

    @Bean
    @ConditionalOnProperty(prefix = "instancescale.ai.gateway.nacos", name = "enabled", havingValue = "true")
    @ConditionalOnMissingBean
    public GatewayNacosDiscovery gatewayNacosDiscovery(AgentRegistry agentRegistry, GatewayProperties gatewayProperties) {
        return new GatewayNacosDiscovery(agentRegistry, gatewayProperties);
    }
}
