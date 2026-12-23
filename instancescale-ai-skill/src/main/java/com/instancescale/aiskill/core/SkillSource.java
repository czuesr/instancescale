package com.instancescale.aiskill.core;

/**
 * Skill 来源枚举：区分能力是本地工具还是远程 MCP 服务。
 *
 * <p>两阶段 Agent 执行模式中的路由参考信息：</p>
 * <ul>
 *   <li>LOCAL：由本项目中的 ToolCallbackProvider 提供的本地工具；</li>
 *   <li>MCP：由外部 MCP Server 提供的远程工具，通过 MCP 协议接入。</li>
 * </ul>
 */
public enum SkillSource {
    /** 本地工具（项目内 @ToolDefinition 注解的 ToolCallbackProvider） */
    LOCAL,
    /** 远程 MCP 服务（通过 MCP 协议连接的外部工具） */
    MCP
}
