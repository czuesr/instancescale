package com.instancescale.mcp.client.core;

import io.modelcontextprotocol.client.McpSyncClient;
import lombok.Getter;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;

/**
 * 单个 MCP Server 对应的 ToolCallbackProvider 实现。
 *
 * <p>MCP 协议与 Spring AI ToolCallback 体系的桥接层：将 MCP Server 提供的工具
 * 封装为 Spring AI 的 ToolCallback 数组，供 ChatClient 的 ToolCallAdvisor 使用。</p>
 *
 * <p>内部委托 SyncMcpToolCallbackProvider（Spring AI 提供的 MCP 工具适配器），
 * 将 McpSyncClient 的工具列表转换为 ToolCallback 数组。</p>
 *
 * <p>在两阶段 Agent 执行模式中的角色：</p>
 * <ul>
 *   <li>SkillProviderRegistry 按 mcpId 索引 McpProvider；</li>
 *   <li>TwoStageAgentExecutor 调用 getToolCallbacks() 获取工具数组。</li>
 * </ul>
 */
@Getter
public class McpProvider implements ToolCallbackProvider {

    private final String mcpId;
    private final String connectionName;
    private final McpSyncClient mcpSyncClient;
    private final SyncMcpToolCallbackProvider delegate;

    public McpProvider(String mcpId, String connectionName, McpSyncClient mcpSyncClient) {
        this.mcpId = mcpId;
        this.connectionName = connectionName;
        this.mcpSyncClient = mcpSyncClient;
        this.delegate = SyncMcpToolCallbackProvider.builder().mcpClients(mcpSyncClient).build();
    }

    @Override
    public ToolCallback[] getToolCallbacks() {
        return delegate.getToolCallbacks();
    }
}