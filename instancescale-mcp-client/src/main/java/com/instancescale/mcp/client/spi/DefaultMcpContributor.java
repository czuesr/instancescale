package com.instancescale.mcp.client.spi;

import com.instancescale.mcp.client.core.Mcp;
import com.instancescale.mcp.client.core.McpToolRegistry;
import org.springframework.ai.tool.ToolCallback;
import java.util.List;

/**
 * 默认 MCP 能力贡献者实现：委托给 McpToolRegistry 完成实际操作。
 *
 * <p>McpContributor SPI 的默认实现，将 MCP 工具注册表的能力直接暴露给上层。</p>
 *
 * <p>数据流向：DefaultMcpContributor → McpToolRegistry → McpProvider → McpSyncClient</p>
 */
public class DefaultMcpContributor implements McpContributor {

    private final McpToolRegistry mcpToolRegistry;

    public DefaultMcpContributor(McpToolRegistry mcpToolRegistry) {
        this.mcpToolRegistry = mcpToolRegistry;
    }

    @Override
    public List<Mcp> listAllSkills() {
        return mcpToolRegistry.listAll();
    }

    @Override
    public ToolCallback[] getToolsBySkillIds(List<String> skillIds) {
        return mcpToolRegistry.getToolsByMcpIds(skillIds);
    }
}