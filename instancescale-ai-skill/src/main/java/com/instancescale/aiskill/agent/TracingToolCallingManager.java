package com.instancescale.aiskill.agent;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.List;

/**
 * 包装 {@link ToolCallingManager}：把每次工具执行记入当前 {@link AgentTrace}（名称 / ok / 耗时）。
 */
public class TracingToolCallingManager implements ToolCallingManager {

    private final ToolCallingManager delegate;

    public TracingToolCallingManager(ToolCallingManager delegate) {
        this.delegate = delegate;
    }

    @Override
    public List<ToolDefinition> resolveToolDefinitions(ToolCallingChatOptions chatOptions) {
        return delegate.resolveToolDefinitions(chatOptions);
    }

    @Override
    public ToolExecutionResult executeToolCalls(Prompt prompt, ChatResponse chatResponse) {
        long t0 = System.nanoTime();
        ToolExecutionResult result = delegate.executeToolCalls(prompt, chatResponse);
        long latencyMs = Math.max(0, (System.nanoTime() - t0) / 1_000_000L);

        AgentTrace trace = BoundedToolCallAdvisor.currentTrace();
        if (trace == null || result == null || result.conversationHistory() == null) {
            return result;
        }
        int round = Math.max(1, BoundedToolCallAdvisor.currentRound());
        for (Message message : result.conversationHistory()) {
            if (!(message instanceof ToolResponseMessage toolMessage)) {
                continue;
            }
            for (ToolResponseMessage.ToolResponse response : toolMessage.getResponses()) {
                Parsed parsed = parseResult(response.responseData());
                trace.addToolSpan(new AgentTrace.ToolSpan(
                        round,
                        response.name() == null ? "unknown" : response.name(),
                        parsed.ok,
                        parsed.error,
                        latencyMs
                ));
            }
        }
        return result;
    }

    private static Parsed parseResult(String raw) {
        if (raw == null || raw.isBlank()) {
            return new Parsed(true, null);
        }
        String text = raw.trim();
        // Spring AI 可能把 String 再 JSON 编码成带引号字符串
        if (text.startsWith("\"") && text.endsWith("\"")) {
            try {
                text = JSON.parseObject(text, String.class);
            } catch (Exception ignored) {
                // keep original
            }
        }
        try {
            JSONObject json = JSON.parseObject(text);
            if (json != null && json.containsKey("ok")) {
                boolean ok = Boolean.TRUE.equals(json.getBoolean("ok"));
                String error = json.getString("error");
                return new Parsed(ok, ok ? null : (error == null ? "tool failed" : error));
            }
        } catch (Exception ignored) {
            // plain text tool result → treat as ok
        }
        return new Parsed(true, null);
    }

    private record Parsed(boolean ok, String error) {}
}
