package com.instancescale.a2a.model;

/**
 * 任务路由结果：由编排 Agent（Base Agent）决定转发到哪个下游 Agent。
 *
 * <p>AI Agent 编排模式的核心数据结构。在多 Agent 架构中，
 * 编排 Agent 根据用户意图和各下游 Agent 的能力描述，生成路由决策。</p>
 *
 * <p>路由决策由 LLM 生成：编排 Agent 将 Agent Card 列表和用户请求一起发送给 LLM，
 * LLM 分析后返回 JSON 格式的路由决策（包含 agentName、skillId、reason）。</p>
 *
 * @param agentName 下游 Agent 名称（对应 Agent Card 中的 name 字段）
 * @param agentUrl  下游 Agent 的 HTTP 地址（从 Agent Card 中获取）
 * @param skillId   下游要执行的技能编码（对应 SkillHandler.skillId()）
 * @param reason    路由到该 Agent 的理由说明（供 LLM 展示与追溯，增强可解释性）
 */
public record TaskRoute(String agentName, String agentUrl, String skillId, String reason) {}