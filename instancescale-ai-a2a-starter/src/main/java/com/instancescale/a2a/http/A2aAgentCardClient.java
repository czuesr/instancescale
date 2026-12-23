package com.instancescale.a2a.http;

import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.JsonNode;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import com.instancescale.a2a.constant.AgentConstants;
import com.instancescale.a2a.model.JsonRpcRequest;
import com.instancescale.a2a.model.JsonRpcResponse;
import com.instancescale.a2a.model.Task;
import com.instancescale.a2a.model.errorcode.AgentErrorCode;
import com.instancescale.common.utils.AssertUtil;
import com.instancescale.model.exception.InstanceScaleException;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A2A 客户端：编排侧（Base Agent）调用下游 Agent 的入口。
 * 提供 Agent Card 拉取与 tasks/send、tasks/get、tasks/cancel 三个 JSON-RPC 方法。
 *
 * <p>A2A 协议的客户端封装，编排 Agent 通过此客户端与下游 Agent 通信：</p>
 * <ul>
 *   <li>getAgentCard()：拉取下游 Agent 的能力清单（Agent Card），用于路由决策；</li>
 *   <li>sendTask()：向下游 Agent 发送任务请求，传递 skillId、对话历史等参数；</li>
 *   <li>getTask()：查询任务当前状态（轮询模式）；</li>
 *   <li>cancelTask()：取消正在执行的任务。</li>
 * </ul>
 *
 * <p>消息反序列化：内置 MessageDeserializer，将 JSON 中的 messageType 映射为
 * Spring AI 的 UserMessage/AssistantMessage/SystemMessage/ToolResponseMessage 类型。</p>
 */
public class A2aAgentCardClient {
    private static final ObjectMapper TASK_MAPPER = JsonMapper.builder()
            .addModule(new SimpleModule().addDeserializer(Message.class, new MessageDeserializer()))
            .build();

    private final A2aHttpClient httpClient;

    public A2aAgentCardClient(A2aHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> getAgentCard(String agentUrl) {
        Map<String, Object> card = httpClient.get(agentUrl + "/.well-known/agent.json", Map.class);
        if (card == null) {
            throw new InstanceScaleException(AgentErrorCode.AGENT_CARD_NOT_EXIST, "Agent Card 返回空响应: " + agentUrl);
        }
        return card;
    }

    public Task sendTask(String agentUrl, String taskId, Long sessionId, String skillId, List<Message> messages) {
        Map<String, Object> params = new HashMap<>();
        params.put(AgentConstants.TASK_ID, taskId);
        params.put(AgentConstants.SESSION_ID, String.valueOf(sessionId));
        params.put(AgentConstants.SKILL_ID, skillId);
        params.put(AgentConstants.HISTORY, messages);

        JsonRpcRequest rpcRequest = new JsonRpcRequest(
                "2.0",
                AgentConstants.TASKS_SEND,
                params,
                UUID.randomUUID().toString().replace("-", "")
        );
        JsonRpcResponse response = postJsonRpc(agentUrl, rpcRequest);
        if (response.getError() != null) {
            throw new RuntimeException("A2A 错误: " + response.getError().getMessage());
        }
        return TASK_MAPPER.convertValue(response.getResult(), Task.class);
    }

    @SuppressWarnings("unchecked")
    public JsonRpcResponse getTask(String agentUrl, String taskId) {
        Map<String, Object> params = Map.of(AgentConstants.TASK_ID, taskId);
        JsonRpcRequest rpcRequest = new JsonRpcRequest(
                "2.0",
                AgentConstants.TASKS_GET,
                params,
                UUID.randomUUID().toString().replace("-", "")
        );
        return postJsonRpc(agentUrl, rpcRequest);
    }

    @SuppressWarnings("unchecked")
    public JsonRpcResponse cancelTask(String agentUrl, String taskId) {
        Map<String, Object> params = Map.of(AgentConstants.TASK_ID, taskId);
        JsonRpcRequest rpcRequest = new JsonRpcRequest(
                "2.0",
                AgentConstants.TASKS_CANCEL,
                params,
                UUID.randomUUID().toString().replace("-", "")
        );
        return postJsonRpc(agentUrl, rpcRequest);
    }

    @SuppressWarnings("unchecked")
    private JsonRpcResponse postJsonRpc(String agentUrl, JsonRpcRequest rpcRequest) {
        JsonRpcResponse body = httpClient.post(agentUrl + "/", rpcRequest, JsonRpcResponse.class);
        AssertUtil.notNull(body, AgentErrorCode.AGENT_CARD_NOT_EXIST);
        return body;
    }

    private static class MessageDeserializer extends ValueDeserializer<Message> {
        @Override
        public Message deserialize(JsonParser p, DeserializationContext ctxt) throws JacksonException {
            JsonNode node = ctxt.readTree(p);
            String messageType = node.path("messageType").asText("");
            String text = node.path("text").asText("");
            return switch (messageType) {
                case "user" -> new UserMessage(text);
                case "assistant" -> new AssistantMessage(text);
                case "system" -> new SystemMessage(text);
                case "tool" -> {
                    List<ToolResponseMessage.ToolResponse> responses = new ArrayList<>();
                    JsonNode responsesNode = node.path("responses");
                    if (responsesNode.isArray()) {
                        for (JsonNode r : responsesNode) {
                            responses.add(new ToolResponseMessage.ToolResponse(
                                    r.path("id").asText(),
                                    r.path("name").asText(),
                                    r.path("responseData").asText()));
                        }
                    }
                    yield ToolResponseMessage.builder().responses(responses).build();
                }
                default -> new UserMessage(text);
            };
        }
    }
}
