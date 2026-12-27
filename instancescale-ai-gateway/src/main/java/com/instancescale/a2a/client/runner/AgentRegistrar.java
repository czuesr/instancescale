package com.instancescale.a2a.client.runner;

import com.instancescale.a2a.client.registry.AgentRegistry;
import com.instancescale.a2a.client.config.GatewayProperties;
import lombok.AllArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;

/**
 * Agent 注册器：应用启动时自动注册所有配置的下游 Agent。
 *
 * <p>实现 ApplicationRunner 接口，在 Spring 容器就绪后自动执行。</p>
 *
 * <p>注册流程：</p>
 * <ul>
 *   <li>从 GatewayProperties.agents 读取配置的 Agent URL 列表；</li>
 *   <li>对每个 URL 调用 AgentRegistry.register() 注册 Agent；</li>
 *   <li>注册过程中会拉取 Agent Card 并解析 Agent 名称和能力描述。</li>
 * </ul>
 *
 * <p>配置示例：</p>
 * <pre>
 * instancescale.ai.gateway.agents:
 *   - name: weather-agent
 *     url: http://localhost:8081
 *   - name: report-agent
 *     url: http://localhost:8082
 * </pre>
 */
@AllArgsConstructor
@Order(0)
public class AgentRegistrar implements ApplicationRunner {

    private final AgentRegistry registry;
    private final GatewayProperties gatewayProperties;

    @Override
    public void run(ApplicationArguments args) {
        if (gatewayProperties.getAgents() == null) {
            return;
        }
        for (GatewayProperties.AgentConfig agent : gatewayProperties.getAgents()) {
            if (agent == null || agent.getUrl() == null || agent.getUrl().isBlank()) {
                continue;
            }
            registry.register(agent.getUrl());
        }
    }
}
