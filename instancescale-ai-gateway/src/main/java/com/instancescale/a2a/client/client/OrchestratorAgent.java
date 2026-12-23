package com.instancescale.a2a.client.client;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.instancescale.a2a.client.registry.AgentRegistry;
import org.springframework.ai.chat.client.ChatClient;

import java.util.*;

/**
 * 编排 Agent（Orchestrator）：AI Gateway 的核心组件。
 *
 * <p>编排模式的核心实现：接收用户请求，通过 LLM 分析意图，路由到合适的下游 Agent 执行。</p>
 *
 * <p>编排流程：</p>
 * <ul>
 *   <li>1. 从 AgentRegistry 获取所有已注册 Agent 的能力摘要（Agent Card）；</li>
 *   <li>2. 将 Agent 摘要和用户请求一起发送给 LLM，由 LLM 决定路由；</li>
 *   <li>3. 解析 LLM 返回的 JSON 路由决策（agentName、skillId、reason）；</li>
 *   <li>4. 通过 A2aClient 向目标 Agent 发送 tasks/send 请求；</li>
 *   <li>5. 从 Task 结果中提取文本输出返回给用户。</li>
 * </ul>
 *
 * <p>AI Agent 通信模式：本组件实现 A2A 协议的编排端（Orchestrator），
 * 通过 JSON-RPC 协议与下游 Agent 通信，实现基于能力的动态路由。</p>
 *
 * <p>与 instancescale-ai-skill 模块的区别：</p>
 * <ul>
 *   <li>本模块：跨 Agent 编排，将请求路由到不同 Agent 实例；</li>
 *   <li>ai-skill：Agent 内部工具路由，在单个 Agent 内选择 Skill。</li>
 * </ul>
 */
public class OrchestratorAgent {

    private final ChatClient chatClient;
    private final AgentRegistry agentRegistry;
    private final A2aClient a2aClient;

    public OrchestratorAgent(
            ChatClient.Builder builder,
            AgentRegistry agentRegistry,
            A2aClient a2aClient) {
        this.agentRegistry = agentRegistry;
        this.a2aClient = a2aClient;
        this.chatClient = builder.build();
    }

    /**
     * 处理用户请求：LLM 决定路由，委托给专业 Agent
     */
    public String handle(String userRequest) {
        // 第一步：让 LLM 分析用户意图，决定调哪个 Agent 的哪个 Skill
        String agentsSummary = agentRegistry.buildAgentsSummary();

        String routingDecision = chatClient.prompt()
                .system("""
                        你是一个任务路由器。根据用户请求和可用 Agent 列表，
                        决定应该调用哪个 Agent 的哪个 Skill。
                        
                        只输出 JSON，格式：
                        {"agentName": "Agent名称", "skillId": "skill-id", "reason": "选择原因"}
                        
                        如果没有合适的 Agent，输出：
                        {"agentName": null, "skillId": null, "reason": "原因"}
                        """)
                .user("可用 Agent：\n" + agentsSummary + "\n\n用户请求：" + userRequest)
                .call()
                .content();

        // 解析路由决策
        RoutingDecision decision = parseDecision(routingDecision);

        if (decision.agentName() == null) {
            return "抱歉，没有找到能处理这个请求的 Agent：" + decision.reason();
        }

        // 第二步：委托给对应 Agent 执行
        AgentRegistry.AgentInfo agentInfo = agentRegistry.getAgent(decision.agentName());
        if (agentInfo == null) {
            return "Agent 不存在：" + decision.agentName();
        }

        String taskId = UUID.randomUUID().toString().replace("-", "");
        // sessionId 在 A2A starter 里是 Long；未关联会话时留空，避免把 UUID 写成数字字段。
        Long sessionId = null;

        List<Map<String, Object>> history = List.of(
                Map.of("messageType", "user", "text", userRequest)
        );

        Map<String, Object> taskResult = a2aClient.sendTask(agentInfo.url(), taskId, sessionId, decision.skillId(), history);

        // 第三步：提取结果
        return extractResultText(taskResult);
    }

    private String extractResultText(Map<String, Object> task) {
        if (task == null) {
            return "任务完成，但无文本输出";
        }
        Object statusMessage = task.get("statusMessage");
        if (statusMessage == null) {
            return "任务完成，但无文本输出";
        }
        if (statusMessage instanceof String text && !text.isBlank()) {
            return text;
        }
        if (!(statusMessage instanceof Map<?, ?> message)) {
            return "任务完成，但无文本输出";
        }
        String direct = firstNonBlank(message.get("text"), message.get("content"));
        if (direct != null) {
            return direct;
        }
        Object parts = message.get("parts");
        if (parts instanceof List<?> list) {
            for (Object part : list) {
                if (!(part instanceof Map<?, ?> map) || !"text".equals(String.valueOf(map.get("type")))) {
                    continue;
                }
                String text = firstNonBlank(map.get("text"));
                if (text != null) {
                    return text;
                }
            }
        }
        return "无文本输出";
    }

    private RoutingDecision parseDecision(String raw) {
        if (raw == null || raw.isBlank()) {
            return new RoutingDecision(null, null, "空路由结果");
        }
        try {
            JSONObject json = JSON.parseObject(unwrapJson(raw));
            if (json == null) {
                return new RoutingDecision(null, null, "解析失败");
            }
            String agentName = blankToNull(json.getString("agentName"));
            String skillId = blankToNull(json.getString("skillId"));
            String reason = json.getString("reason");
            if (agentName == null) {
                return new RoutingDecision(null, null, reason != null ? reason : "未找到合适 Agent");
            }
            return new RoutingDecision(agentName, skillId, reason);
        } catch (Exception ex) {
            return new RoutingDecision(null, null, "解析失败");
        }
    }

    private static String unwrapJson(String raw) {
        String text = raw.trim();
        int fence = text.indexOf("```");
        if (fence >= 0) {
            text = text.substring(fence + 3);
            if (text.startsWith("json")) {
                text = text.substring(4);
            }
            int endFence = text.lastIndexOf("```");
            if (endFence >= 0) {
                text = text.substring(0, endFence);
            }
            text = text.trim();
        }
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return text.substring(start, end + 1);
        }
        return text;
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank() || "null".equalsIgnoreCase(value)) {
            return null;
        }
        return value;
    }

    private static String firstNonBlank(Object... values) {
        for (Object value : values) {
            if (value instanceof String text && !text.isBlank()) {
                return text;
            }
        }
        return null;
    }

    record RoutingDecision(String agentName, String skillId, String reason) {}
}