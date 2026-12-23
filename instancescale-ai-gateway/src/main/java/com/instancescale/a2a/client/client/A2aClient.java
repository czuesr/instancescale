package com.instancescale.a2a.client.client;

import org.springframework.http.*;
import org.springframework.web.client.RestTemplate;

import java.util.*;

/**
 * A2A 协议客户端：编排 Agent 调用下游 Agent 的 HTTP 通信层。
 *
 * <p>封装 A2A 协议的 JSON-RPC 请求，提供以下方法：</p>
 * <ul>
 *   <li>getAgentCard()：拉取下游 Agent 的 Agent Card（/.well-known/agent.json）；</li>
 *   <li>sendTask()：发送 tasks/send 请求，传递 skillId 和对话历史；</li>
 *   <li>getTask()：发送 tasks/get 请求，查询任务状态；</li>
 *   <li>cancelTask()：发送 tasks/cancel 请求，取消任务。</li>
 * </ul>
 *
 * <p>与 instancescale-ai-a2a-starter 中的 A2aAgentCardClient 类似，
 * 但本类更轻量（基于 Map 而非强类型），适用于 Gateway 编排场景。</p>
 *
 * <p>扩展点：支持通过 HttpHeaders 添加鉴权信息（如 Bearer Token）。</p>
 */
public class A2aClient {

    private final RestTemplate restTemplate;

    public A2aClient(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    /**
     * 获取 Agent Card
     */
    public Map<String, Object> getAgentCard(String agentUrl) {
        String cardUrl = join(agentUrl, "/.well-known/agent.json");
        ResponseEntity<Map> response = restTemplate.getForEntity(cardUrl, Map.class);
        return response.getBody();
    }

    /**
     * 发送任务（同步，等任务完成后返回）
     */
    public Map<String, Object> sendTask(String agentUrl, String taskId, Long sessionId, String skillId, List<Map<String, Object>> history) {
        Map<String, Object> params = new HashMap<>();
        params.put("id", taskId);
        params.put("sessionId", sessionId);
        params.put("skillId", skillId);
        params.put("history", history);

        Map<String, Object> rpcRequest = Map.of("jsonrpc", "2.0", "method", "tasks/send", "params", params, "id", UUID.randomUUID().toString());

        return postJsonRpc(agentUrl, rpcRequest);
    }

    /**
     * 查询任务状态
     */
    public Map<String, Object> getTask(String agentUrl, String taskId) {
        Map<String, Object> rpcRequest = Map.of(
                "jsonrpc", "2.0",
                "method", "tasks/get",
                "params", Map.of("id", taskId),
                "id", UUID.randomUUID().toString()
        );
        return postJsonRpc(agentUrl, rpcRequest);
    }

    /**
     * 取消任务
     */
    public Map<String, Object> cancelTask(String agentUrl, String taskId) {
        Map<String, Object> rpcRequest = Map.of(
                "jsonrpc", "2.0",
                "method", "tasks/cancel",
                "params", Map.of("id", taskId),
                "id", UUID.randomUUID().toString()
        );
        return postJsonRpc(agentUrl, rpcRequest);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> postJsonRpc(String agentUrl, Map<String, Object> rpcRequest) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        // 如果需要鉴权，在这里加 Authorization header
        // headers.setBearerAuth(apiKey);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(rpcRequest, headers);

        ResponseEntity<Map> response = restTemplate.postForEntity(join(agentUrl, "/"), entity, Map.class);
        Map<String, Object> body = response.getBody();

        if (body == null) {
            throw new RuntimeException("空响应");
        }
        if (body.containsKey("error") && body.get("error") != null) {
            Map<String, Object> error = (Map<String, Object>) body.get("error");
            throw new RuntimeException("A2A 错误: " + error.get("message"));
        }

        return (Map<String, Object>) body.get("result");
    }

    private static String join(String agentUrl, String path) {
        if (agentUrl == null || agentUrl.isBlank()) {
            throw new IllegalArgumentException("agentUrl 不能为空");
        }
        String base = agentUrl.endsWith("/") ? agentUrl.substring(0, agentUrl.length() - 1) : agentUrl;
        return base + path;
    }
}