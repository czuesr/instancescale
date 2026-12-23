package com.instancescale.mcp.client.config;

import com.instancescale.mcp.client.core.McpRegistrar;
import com.instancescale.mcp.client.core.McpToolRegistry;
import com.instancescale.mcp.client.spi.DefaultMcpContributor;
import com.instancescale.mcp.client.spi.McpContributor;
import com.instancescale.mcp.client.transport.McpClientManager;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * MCP 客户端自动配置类。
 *
 * <p>装配 MCP 协议集成的所有核心组件：</p>
 * <ul>
 *   <li>McpClientManager：连接生命周期管理器，初始化所有配置的 MCP 连接；</li>
 *   <li>McpToolRegistry：工具注册表，管理所有 MCP Skill 的元信息和工具提供者；</li>
 *   <li>McpRegistrar：注册器，启动时将 MCP 连接注册为 Skill；</li>
 *   <li>McpContributor：SPI 实现，供上层 Skill 框架访问 MCP 工具。</li>
 * </ul>
 *
 * <p>装配顺序：McpClientManager → McpToolRegistry → McpRegistrar → McpContributor
 * 每个步骤依赖前一步骤的结果。</p>
 *
 * <p>装配条件：仅在 instancescale.mcp.client.enabled=true（默认 true）时装配。</p>
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "instancescale.mcp.client", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(McpClientProperties.class)
public class McpClientAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public McpClientManager mcpClientManager(McpClientProperties properties) {
        McpClientManager manager = new McpClientManager(properties);
        manager.initialize();
        return manager;
    }

    @Bean
    @ConditionalOnMissingBean
    public McpToolRegistry mcpToolRegistry() {
        return new McpToolRegistry();
    }

    @Bean
    @ConditionalOnMissingBean
    public McpRegistrar mcpRegistrar(McpClientManager mcpClientManager, McpToolRegistry mcpToolRegistry) {
        McpRegistrar registrar = new McpRegistrar(mcpClientManager, mcpToolRegistry);
        registrar.register();
        return registrar;
    }

    @Bean
    @ConditionalOnMissingBean
    public McpContributor mcpContributor(McpToolRegistry mcpToolRegistry) {
        return new DefaultMcpContributor(mcpToolRegistry);
    }
}