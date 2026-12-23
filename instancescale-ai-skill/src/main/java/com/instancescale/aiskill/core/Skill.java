package com.instancescale.aiskill.core;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * Skill 元数据实体：描述一个能力单元（本地工具集或 MCP 远程服务）。
 *
 * <p>两阶段 Agent 执行模式中的核心数据结构：</p>
 * <ul>
 *   <li>阶段1（路由）：ChatRouter 根据 Skill 列表决定调用哪些 skillId；</li>
 *   <li>阶段2（执行）：TwoStageAgentExecutor 按 skillId 加载对应的 ToolCallback 数组。</li>
 * </ul>
 *
 * <p>数据来源：</p>
 * <ul>
 *   <li>本地 Skill：由 @ToolDefinition 注解的 ToolCallbackProvider 提供；</li>
 *   <li>MCP Skill：由 McpContributor.listAllSkills() 提供远程 MCP 服务的能力描述。</li>
 * </ul>
 *
 * <p>SkillSource 枚举区分能力来源（LOCAL/MCP），供路由阶段参考。</p>
 */
@Data
@Builder
public class Skill {

    /** Skill 唯一标识，路由阶段使用此 ID 匹配用户意图 */
    private String skillId;
    /** Skill 展示名称，用于路由提示词中的能力描述 */
    private String name;
    /** Skill 功能描述，供 LLM 理解能力语义 */
    private String description;
    /** 提供此 Skill 的类全限定名（本地为 ToolCallbackProvider，MCP 为 McpProvider） */
    private String providerClass;
    /** 此 Skill 包含的工具名称列表，供路由阶段参考 */
    private List<String> toolNames;
    /** 工具数量 */
    private int toolCount;
    /** 能力来源：LOCAL（本地工具）或 MCP（远程 MCP 服务） */
    private SkillSource source;
}