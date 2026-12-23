package com.instancescale.mcp.client.spi;

import com.instancescale.mcp.client.core.Mcp;
import org.springframework.ai.tool.ToolCallback;
import java.util.List;

/**
 * MCP 能力贡献者 SPI 接口：供上层 Starter（instancescale-ai-skill）访问 MCP 技能和工具。
 *
 * <p>MCP 协议与 Skill 框架的桥接层：将 MCP Server 提供的工具封装为 Skill 概念，
 * 供两阶段 Agent 执行模式中的路由和执行使用。</p>
 *
 * <p>方法说明：</p>
 * <ul>
 *   <li>listAllSkills()：返回所有已注册的 MCP Skill 元信息；</li>
 *   <li>getToolsBySkillIds()：按 skillId 列表获取对应的 ToolCallback 数组。</li>
 * </ul>
 *
 * <p>默认实现 {@link DefaultMcpContributor} 委托给 McpToolRegistry。</p>
 */
public interface McpContributor {

    List<Mcp> listAllSkills();

    ToolCallback[] getToolsBySkillIds(List<String> skillIds);
}