package com.instancescale.mcp.client.core;

import com.instancescale.mcp.client.transport.McpTransportType;
import lombok.Builder;
import lombok.Data;
import java.util.List;

/**
 * MCP Skill 元数据：描述一个 MCP 连接的能力信息。
 *
 * <p>MCP 协议集成的核心数据结构：存储 MCP 连接的元信息，
 * 供 SkillProviderRegistry 和 SkillCatalog 使用。</p>
 *
 * <p>与 Skill 模块的映射关系：</p>
 * <ul>
 *   <li>mcpId → Skill.skillId：路由标识；</li>
 *   <li>name → Skill.name：展示名称；</li>
 *   <li>description → Skill.description：能力描述；</li>
 *   <li>toolNames → Skill.toolNames：工具列表。</li>
 * </ul>
 *
 * <p>McpSource 区分 LOCAL（本地 MCP）和 EXTERNAL（远程 MCP Server）。</p>
 */
@Data
@Builder
public class Mcp {

    private String mcpId;
    private String connectionName;
    private String name;
    private String description;
    private McpTransportType transport;
    private List<String> toolNames;
    private int toolCount;
    private McpSource source;
}