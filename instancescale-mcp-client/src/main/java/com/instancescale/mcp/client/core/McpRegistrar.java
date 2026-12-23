package com.instancescale.mcp.client.core;

import com.instancescale.mcp.client.config.McpConnectionProperties;
import com.instancescale.mcp.client.transport.ManagedMcpClient;
import com.instancescale.mcp.client.transport.McpClientManager;
import com.instancescale.mcp.client.transport.McpTransportType;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import java.util.ArrayList;
import java.util.List;

/**
 * MCP 连接注册器：启动时将 MCP 连接注册为 Skill。
 *
 * <p>MCP 协议与 Skill 框架的桥接层：在应用启动时，遍历所有已初始化的 MCP 连接，
 * 拉取工具列表，构建 Mcp 元信息和 McpProvider，注册到 McpToolRegistry。</p>
 *
 * <p>注册流程：</p>
 * <ul>
 *   <li>1. 遍历 McpClientManager 中所有已初始化的连接；</li>
 *   <li>2. 调用 listTools() 拉取每个连接的工具列表；</li>
 *   <li>3. 构建 Mcp 元信息（mcpId、name、description、toolNames 等）；</li>
 *   <li>4. 创建 McpProvider（封装 McpSyncClient 的 ToolCallbackProvider）；</li>
 *   <li>5. 注册到 McpToolRegistry，供 SkillProviderRegistry 使用。</li>
 * </ul>
 *
 * <p>Mcp ID 格式：由 McpClientManager.buildId() 生成，格式为 "{prefix}:{connectionName}"。</p>
 */
@Slf4j
public class McpRegistrar {

    private final McpClientManager mcpClientManager;
    private final McpToolRegistry mcpToolRegistry;

    public McpRegistrar(McpClientManager mcpClientManager, McpToolRegistry mcpToolRegistry) {
        this.mcpClientManager = mcpClientManager;
        this.mcpToolRegistry = mcpToolRegistry;
    }

    /**
     * 执行注册：遍历所有已初始化的 MCP 连接并注册为 Skill。
     */
    public void register() {
        mcpClientManager.getClients().forEach(this::registerManagedClient);
        log.info("[McpSkillRegistrar] MCP Skill 注册完成: total={}", mcpToolRegistry.size());
    }

    /**
     * 注册单个 MCP 连接为 Skill。
     *
     * <p>步骤：拉取工具列表 → 解析元信息 → 创建 McpProvider → 注册到 McpToolRegistry</p>
     */
    private void registerManagedClient(String connectionName, ManagedMcpClient managedClient) {
        if (!managedClient.isInitialized()) {
            log.warn("[McpSkillRegistrar] 连接 [{}] 未初始化，跳过 Skill 注册", connectionName);
            return;
        }
        try {
            // 拉取 MCP Server 的工具列表
            McpSchema.ListToolsResult toolsResult = managedClient.getClient().listTools();
            List<String> toolNames = extractToolNames(toolsResult);
            McpConnectionProperties connection = managedClient.getConnection();
            String mcpId = mcpClientManager.buildId(connectionName);

            // 构建 MCP Skill 元信息
            Mcp mcp = Mcp.builder()
                    .mcpId(mcpId)
                    .connectionName(connectionName)
                    .name(resolveSkillName(connectionName, connection))
                    .description(resolveSkillDescription(connectionName, connection, toolNames))
                    .transport(connection.getTransport())
                    .toolNames(toolNames)
                    .toolCount(toolNames.size())
                    .source(connection.getTransport() == McpTransportType.STDIO ? McpSource.LOCAL : McpSource.EXTERNAL)
                    .build();

            // 创建 McpProvider 并注册
            McpProvider provider = new McpProvider(mcpId, connectionName, managedClient.getClient());
            mcpToolRegistry.register(mcp, provider);
        } catch (Exception ex) {
            log.error("[McpSkillRegistrar] 连接 [{}] Skill 注册失败: {}", connectionName, ex.getMessage(), ex);
        }
    }

    /**
     * 从 MCP ListToolsResult 中提取工具名称列表。
     */
    private List<String> extractToolNames(McpSchema.ListToolsResult toolsResult) {
        List<String> toolNames = new ArrayList<>();
        if (toolsResult == null || toolsResult.tools() == null) {
            return toolNames;
        }
        for (McpSchema.Tool tool : toolsResult.tools()) {
            if (tool != null && StringUtils.hasText(tool.name())) {
                toolNames.add(tool.name());
            }
        }
        return toolNames;
    }

    /**
     * 解析 Skill 名称：优先使用配置中的 name，否则使用连接名称。
     */
    private String resolveSkillName(String connectionName, McpConnectionProperties connection) {
        if (StringUtils.hasText(connection.getName())) {
            return connection.getName();
        }
        return connectionName;
    }

    /**
     * 解析 Skill 描述：优先使用配置中的 description，否则自动生成。
     */
    private String resolveSkillDescription(String connectionName, McpConnectionProperties connection, List<String> toolNames) {
        if (StringUtils.hasText(connection.getDescription())) {
            return connection.getDescription();
        }
        return "MCP 服务 " + connectionName + "，提供工具: " + String.join(", ", toolNames);
    }
}
