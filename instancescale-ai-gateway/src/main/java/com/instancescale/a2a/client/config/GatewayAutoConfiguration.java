package com.instancescale.a2a.client.config;

import com.instancescale.a2a.client.client.A2aClient;
import com.instancescale.a2a.client.client.OrchestratorAgent;
import com.instancescale.a2a.client.controller.GatewayController;
import com.instancescale.a2a.client.registry.AgentRegistry;
import com.instancescale.a2a.client.runner.AgentRegistrar;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/**
 * AI Gateway 自动配置类。
 *
 * <p>装配 AI Gateway 的所有核心组件：</p>
 * <ul>
 *   <li>RestTemplate：HTTP 客户端，连接超时 5s，读取超时 60s；</li>
 *   <li>A2aClient：A2A 协议客户端，封装 JSON-RPC 请求；</li>
 *   <li>AgentRegistry：Agent 注册表，管理所有已注册 Agent 的信息；</li>
 *   <li>AgentRegistrar：Agent 注册器，启动时自动注册配置的 Agent；</li>
 *   <li>OrchestratorAgent：编排 Agent，通过 LLM 进行路由决策；</li>
 *   <li>GatewayController：通过 @Import 暴露 /api/gateway/ask，宿主应用不必扫描本包。</li>
 * </ul>
 *
 * <p>装配条件：仅在 instancescale.ai.gateway.enabled=true（默认 true）时装配。</p>
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "instancescale.ai.gateway", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(GatewayProperties.class)
@Import(GatewayController.class)
public class GatewayAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public RestTemplate gatewayRestTemplate(ObjectProvider<ClientHttpRequestInterceptor> interceptors,
                                            GatewayProperties gatewayProperties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(gatewayProperties.getConnectTimeoutMs() > 0
                ? gatewayProperties.getConnectTimeoutMs() : 5000);
        factory.setReadTimeout(gatewayProperties.getReadTimeoutMs() > 0
                ? gatewayProperties.getReadTimeoutMs() : 60_000);
        RestTemplate restTemplate = new RestTemplate(factory);
        interceptors.orderedStream().forEach(restTemplate.getInterceptors()::add);
        return restTemplate;
    }

    @Bean
    @ConditionalOnMissingBean
    public A2aClient a2aClient(RestTemplate gatewayRestTemplate) {
        return new A2aClient(gatewayRestTemplate);
    }

    @Bean
    @ConditionalOnMissingBean
    public AgentRegistry agentRegistry(A2aClient a2aClient) {
        return new AgentRegistry(a2aClient);
    }

    @Bean
    @ConditionalOnMissingBean
    public AgentRegistrar agentRegistrar(AgentRegistry agentRegistry, GatewayProperties gatewayProperties) {
        return new AgentRegistrar(agentRegistry, gatewayProperties);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnClass(name = "org.springframework.ai.chat.client.ChatClient")
    public OrchestratorAgent orchestratorAgent(org.springframework.ai.chat.client.ChatClient.Builder builder,
                                               AgentRegistry agentRegistry,
                                               A2aClient a2aClient) {
        return new OrchestratorAgent(builder, agentRegistry, a2aClient);
    }

    @Bean
    @ConditionalOnMissingClass("com.alibaba.nacos.api.naming.NamingService")
    @ConditionalOnProperty(prefix = "instancescale.ai.gateway.nacos", name = "enabled", havingValue = "true")
    public Object gatewayNacosClientMissing() {
        throw new IllegalStateException("instancescale.ai.gateway.nacos.enabled=true 需要依赖 com.alibaba.nacos:nacos-client");
    }
}
