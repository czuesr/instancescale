package com.instancescale.aiskill.agent;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.ToolCallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.model.tool.ToolCallingManager;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 有界工具循环：在 Spring AI ToolCallAdvisor 之上强制 maxRounds。
 */
public class BoundedToolCallAdvisor extends ToolCallAdvisor {

    public static final String CTX_ROUNDS = "instancescale.agent.toolRounds";
    public static final String CTX_TRUNCATED = "instancescale.agent.truncated";
    public static final String CTX_TRACE = "instancescale.agent.trace";

    private final int maxRounds;
    private static final ThreadLocal<Integer> CURRENT_ROUND = ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<AgentTrace> TRACE = new ThreadLocal<>();

    public BoundedToolCallAdvisor(ToolCallingManager toolCallingManager, int maxRounds) {
        super(toolCallingManager, DEFAULT_TOOL_EXECUTION_ELIGIBILITY_CHECKER, Integer.MIN_VALUE + 300, false);
        this.maxRounds = Math.max(1, maxRounds);
    }

    public static void bindTrace(AgentTrace trace) {
        TRACE.set(trace);
        CURRENT_ROUND.set(0);
    }

    public static void clearTrace() {
        TRACE.remove();
        CURRENT_ROUND.remove();
    }

    public static AgentTrace currentTrace() {
        return TRACE.get();
    }

    public static int currentRound() {
        Integer n = CURRENT_ROUND.get();
        return n == null ? 0 : n;
    }

    @Override
    protected ChatClientRequest doInitializeLoop(ChatClientRequest chatClientRequest, CallAdvisorChain chain) {
        CURRENT_ROUND.set(0);
        return super.doInitializeLoop(chatClientRequest, chain);
    }

    @Override
    protected ChatClientResponse doAfterCall(ChatClientResponse chatClientResponse, CallAdvisorChain chain) {
        ChatClientResponse after = super.doAfterCall(chatClientResponse, chain);
        ChatResponse response = after.chatResponse();
        if (response == null || !response.hasToolCalls()) {
            return after;
        }
        int n = currentRound() + 1;
        CURRENT_ROUND.set(n);
        AgentTrace trace = TRACE.get();
        if (trace != null) {
            trace.addToolRound(n, "model requested tool calls");
        }
        Map<String, Object> ctx = new HashMap<>(after.context());
        ctx.put(CTX_ROUNDS, n);
        if (n >= maxRounds) {
            ctx.put(CTX_TRUNCATED, true);
            if (trace != null) {
                trace.markTruncated("maxToolRounds=" + maxRounds);
            }
            String msg = "已达到最大工具调用轮次 " + maxRounds + "。请仅基于已收集的工具结果，给出最终中文回答，不要再调用工具。";
            ChatResponse capped = ChatResponse.builder()
                    .generations(List.of(new Generation(new AssistantMessage(msg))))
                    .build();
            return ChatClientResponse.builder().chatResponse(capped).context(ctx).build();
        }
        return ChatClientResponse.builder().chatResponse(response).context(ctx).build();
    }

    @Override
    protected ChatClientResponse doFinalizeLoop(ChatClientResponse chatClientResponse, CallAdvisorChain chain) {
        try {
            return super.doFinalizeLoop(chatClientResponse, chain);
        } finally {
            CURRENT_ROUND.remove();
        }
    }
}
