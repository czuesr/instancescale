package com.instancescale.a2a.client.registry;

import com.instancescale.a2a.client.client.A2aClient;
import lombok.RequiredArgsConstructor;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Agent 注册表：管理所有已注册下游 Agent 的信息。
 *
 * <p>AI Gateway 的核心数据结构：存储所有已注册 Agent 的 Agent Card 和 URL，
 * 供 OrchestratorAgent 构建路由决策参考。</p>
 *
 * <p>注册流程：</p>
 * <ul>
 *   <li>应用启动时，AgentRegistrar 从配置中读取 Agent URL 列表；</li>
 *   <li>对每个 URL 调用 getAgentCard() 拉取 Agent Card；</li>
 *   <li>以 Agent 名称为 key 存入注册表。</li>
 * </ul>
 *
 * <p>路由支持：buildAgentsSummary() 方法生成所有 Agent 的能力摘要文本，
 * 供 OrchestratorAgent 的 LLM 路由决策使用。</p>
 */
@RequiredArgsConstructor
public class AgentRegistry {

    private final A2aClient a2aClient;

    // key: Agent 名称，value: Agent 信息（Card + URL）
    private final Map<String, AgentInfo> agents = new ConcurrentHashMap<>();

    /**
     * 注册一个 Agent（启动时或动态注册）
     */
    public void register(String agentUrl) {
        Map<String, Object> card = a2aClient.getAgentCard(agentUrl);
        if (card == null || !(card.get("name") instanceof String name) || name.isBlank()) {
            throw new IllegalStateException("Agent Card 缺少 name: " + agentUrl);
        }
        agents.put(name, new AgentInfo(name, agentUrl, card));
    }

    /**
     * 获取所有 Agent 的能力摘要（用于喂给 LLM 做编排判断）
     */
    public String buildAgentsSummary() {
        StringBuilder sb = new StringBuilder("可用的 Agent 列表：\n\n");
        agents.forEach((name, info) -> {
            sb.append("## ").append(name).append("\n");
            sb.append("URL: ").append(info.url()).append("\n");
            sb.append("描述: ").append(info.card().get("description")).append("\n");

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> skills = (List<Map<String, Object>>) info.card().get("skills");
            if (skills != null) {
                sb.append("Skills:\n");
                skills.forEach(skill ->
                    sb.append("  - [").append(skill.get("id")).append("] ")
                      .append(skill.get("name")).append(": ")
                      .append(skill.get("description")).append("\n")
                );
            }
            sb.append("\n");
        });
        return sb.toString();
    }

    /**
     * 按 Agent 名称下线。Nacos 实例消失时调用。
     */
    public void unregister(String name) {
        if (name != null) {
            agents.remove(name);
        }
    }

    /**
     * 按注册 URL 下线，避免误删同名但地址已经换成静态配置的 Agent。
     */
    public void unregisterUrl(String url) {
        if (url == null || url.isBlank()) {
            return;
        }
        String normalized = trimSlash(url);
        agents.entrySet().removeIf(entry -> normalized.equals(trimSlash(entry.getValue().url())));
    }

    public boolean containsUrl(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        String normalized = trimSlash(url);
        return agents.values().stream().anyMatch(info -> normalized.equals(trimSlash(info.url())));
    }

    public AgentInfo getAgent(String name) {
        return agents.get(name);
    }

    private static String trimSlash(String url) {
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    public record AgentInfo(String name, String url, Map<String, Object> card) {}
}
