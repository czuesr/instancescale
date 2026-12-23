package com.instancescale.a2a.model;

import lombok.Data;

import java.util.List;

/**
 * Agent Card：对下游（编排 Agent）暴露的能力清单。
 * 通过 GET /.well-known/agent.json 开放，供编排侧订阅与路由决策使用。
 *
 * <p>A2A 协议的核心发现机制：编排 Agent 启动时拉取所有下游 Agent 的 Agent Card，
 * 解析 skills 列表后构建路由决策表，实现基于能力的动态路由。</p>
 *
 * <p>字段说明：</p>
 * <ul>
 *   <li>name：Agent 唯一名称，用于编排侧标识和路由；</li>
 *   <li>url：Agent 的 HTTP 基础地址，tasks/send 请求发送到此地址；</li>
 *   <li>skills：Agent 提供的能力列表，每个 Skill 包含 id、name、description 等元信息；</li>
 *   <li>streaming/pushNotifications：能力声明，供编排侧选择通信模式。</li>
 * </ul>
 *
 * <p>与 SkillHandler 的关系：AgentCardController 自动扫描所有 SkillHandler Bean，
 * 将其元信息映射为 Skill 对象列表。</p>
 */
@Data
public class AgentCard {
    private String name;
    private String description;
    private String url;
    private String version;
    private boolean streaming;
    private boolean pushNotifications;
    private List<String> defaultInputModes;
    private List<String> defaultOutputModes;
    private List<Skill> skills;
}