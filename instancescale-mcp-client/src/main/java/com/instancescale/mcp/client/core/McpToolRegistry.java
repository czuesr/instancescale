package com.instancescale.mcp.client.core;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.util.CollectionUtils;
import java.util.*;

/**
 * MCP 工具注册表：管理所有 MCP Skill 的元信息和工具提供者。
 *
 * <p>MCP 协议集成的核心数据结构：存储所有已注册 MCP 连接的 Skill 元信息和 ToolCallbackProvider。</p>
 *
 * <p>双 Map 设计：</p>
 * <ul>
 *   <li>providerMap：mcpId → McpProvider（工具提供者），用于加载 ToolCallback；</li>
 *   <li>metaMap：mcpId → Mcp（元信息），用于路由阶段的能力描述。</li>
 * </ul>
 *
 * <p>注册流程：McpRegistrar 调用 register() 方法，将 MCP 连接的元信息和工具提供者注册到此表。</p>
 *
 * <p>查询方式：</p>
 * <ul>
 *   <li>listAll()：返回所有 MCP Skill 的元信息（供 ChatRouter 路由决策）；</li>
 *   <li>getToolsByMcpIds()：按 mcpId 列表获取 ToolCallback 数组（供 TwoStageAgentExecutor 加载工具）。</li>
 * </ul>
 */
@Slf4j
public class McpToolRegistry {

    // 存储 skill 提供者
    private final Map<String, McpProvider> providerMap = new LinkedHashMap<>();
    // 存储 skill 的元信息
    private final Map<String, Mcp> metaMap = new LinkedHashMap<>();

    public void register(Mcp mcp, McpProvider provider) {
        providerMap.put(mcp.getMcpId(), provider);
        metaMap.put(mcp.getMcpId(), mcp);
        log.info("[McpToolRegistry] 注册 MCP Skill: skillId={}, tools={}", mcp.getMcpId(), mcp.getToolCount());
    }

    public List<Mcp> listAll() {
        return List.copyOf(metaMap.values());
    }

    public Optional<Mcp> getMcp(String mcpId) {
        return Optional.ofNullable(metaMap.get(mcpId));
    }

    public Optional<McpProvider> getProvider(String skillId) {
        return Optional.ofNullable(providerMap.get(skillId));
    }

    public ToolCallback[] getToolsByMcpIds(List<String> mcpIds) {
        if (CollectionUtils.isEmpty(mcpIds)) {
            return new ToolCallback[0];
        }
        List<ToolCallback> tools = new ArrayList<>();
        for (String mcpId : mcpIds) {
            McpProvider provider = providerMap.get(mcpId);
            if (provider != null) {
                Collections.addAll(tools, provider.getToolCallbacks());
            }
        }
        log.debug("[McpToolRegistry] 按 mcp 获取工具: mcpIds={}, count={}", mcpIds, tools.size());
        return tools.toArray(new ToolCallback[0]);
    }

    public Map<String, McpProvider> getProviderMap() {
        return Collections.unmodifiableMap(providerMap);
    }

    public int size() {
        return providerMap.size();
    }
}