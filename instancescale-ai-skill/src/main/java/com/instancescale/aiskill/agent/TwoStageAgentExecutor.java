package com.instancescale.aiskill.agent;

import com.instancescale.aiskill.config.AiSkillProperties;
import com.instancescale.aiskill.core.SkillProviderRegistry;
import com.instancescale.aiskill.spi.ChatClientRegistry;
import com.instancescale.aiskill.tools.AgentControlToolProvider;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.ToolCallback;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * 两阶段 Agent：目录约束路由 → 有界工具循环（带 span）→ 可选反思。
 */
@Slf4j
public class TwoStageAgentExecutor {

    private final ChatRouter chatRouter;
    private final SkillProviderRegistry skillProviderRegistry;
    private final ChatClientRegistry chatClientRegistry;
    private final ToolCallingManager toolCallingManager;
    private final AiSkillProperties properties;
    private final AgentControlToolProvider controlTools;

    public TwoStageAgentExecutor(ChatRouter chatRouter,
                                 SkillProviderRegistry skillProviderRegistry,
                                 ChatClientRegistry chatClientRegistry,
                                 ToolCallingManager toolCallingManager,
                                 AiSkillProperties properties,
                                 AgentControlToolProvider controlTools) {
        this.chatRouter = chatRouter;
        this.skillProviderRegistry = skillProviderRegistry;
        this.chatClientRegistry = chatClientRegistry;
        this.toolCallingManager = toolCallingManager;
        this.properties = properties;
        this.controlTools = controlTools;
    }

    public TwoStageAgentExecutor(ChatRouter chatRouter,
                                 SkillProviderRegistry skillProviderRegistry,
                                 ChatClientRegistry chatClientRegistry,
                                 ToolCallingManager toolCallingManager,
                                 AiSkillProperties properties) {
        this(chatRouter, skillProviderRegistry, chatClientRegistry, toolCallingManager, properties, null);
    }

    public ChatClient.ChatClientRequestSpec applyTools(
            ChatClient.ChatClientRequestSpec spec,
            String userMessage,
            String modelName) {
        RouteDecision decision = chatRouter.routeDetailed(userMessage, modelName);
        ToolCallback[] tools = mergeControlTools(
                skillProviderRegistry.getToolCallbacksBySkillIds(decision.acceptedSkillIds()));
        log.info("[TwoStageAgentExecutor] applyTools: accepted={}, rejected={}, tools={}",
                decision.acceptedSkillIds(), decision.rejectedSkillIds(), tools.length);
        if (tools.length > 0) {
            int max = properties.getMaxToolRounds();
            spec = spec.advisors(new BoundedToolCallAdvisor(tracingManager(), max))
                    .toolCallbacks(tools);
        }
        return spec;
    }

    public ChatClient.ChatClientRequestSpec buildToolChatSpec(ChatRequest request) {
        RouteDecision decision = chatRouter.routeDetailed(request.getUserMessage(), request.getModelName());
        List<String> skillIds = mergeHints(request, decision.acceptedSkillIds());
        return buildToolChatSpec(request, skillIds);
    }

    private ChatClient.ChatClientRequestSpec buildToolChatSpec(ChatRequest request, List<String> skillIds) {
        ToolCallback[] tools = mergeControlTools(skillProviderRegistry.getToolCallbacksBySkillIds(skillIds));
        log.info("[TwoStageAgentExecutor] buildToolChatSpec skillIds={}, tools={}", skillIds, tools.length);

        ChatClient chatClient = resolveChatClient(request);
        int max = request.getMaxToolRounds() != null ? request.getMaxToolRounds() : properties.getMaxToolRounds();

        ChatClient.ChatClientRequestSpec spec;
        if (tools.length > 0) {
            spec = chatClient.prompt()
                    .advisors(new BoundedToolCallAdvisor(tracingManager(), max))
                    .system(properties.getExecutorSystemPrompt())
                    .toolCallbacks(tools)
                    .user(request.getUserMessage());
        } else {
            spec = chatClient.prompt()
                    .system(properties.getExecutorSystemPrompt())
                    .user(request.getUserMessage());
        }
        return applyConversationId(spec, request);
    }

    public AgentTurn execute(ChatRequest request) {
        return executeInternal(request, null);
    }

    /**
     * 流式执行：先 route，再按工具 span 推 tool-call/tool-result，最后按块推 text-delta，以 done 收束。
     * 工具循环仍走有界 call（Spring AI tool stream 不稳定时的务实路径）。
     */
    public void executeStream(ChatRequest request, Consumer<AgentStreamEvent> sink) {
        if (sink == null) {
            execute(request);
            return;
        }
        try {
            executeInternal(request, sink);
        } catch (Exception e) {
            log.warn("[TwoStageAgentExecutor] executeStream failed: {}", e.getMessage());
            sink.accept(AgentStreamEvent.builder()
                    .type(AgentStreamEvent.Type.ERROR)
                    .sessionId(request.getConversationId())
                    .error(e.getMessage())
                    .build());
        }
    }

    private AgentTurn executeInternal(ChatRequest request, Consumer<AgentStreamEvent> sink) {
        if (request.getDepth() > properties.getMaxAgentDepth()) {
            AgentTrace depthTrace = new AgentTrace();
            depthTrace.markTruncated("maxAgentDepth=" + properties.getMaxAgentDepth());
            AgentTurn turn = AgentTurn.builder()
                    .text("已达到最大 Agent 嵌套深度 " + properties.getMaxAgentDepth() + "，拒绝继续派生子任务。")
                    .skillIds(List.of())
                    .toolRounds(0)
                    .truncated(true)
                    .depth(request.getDepth())
                    .trace(depthTrace)
                    .build();
            emitDone(sink, request, turn);
            return turn;
        }

        AgentTrace trace = new AgentTrace();
        RouteDecision decision = chatRouter.routeDetailed(request.getUserMessage(), request.getModelName());
        trace.setRejectedSkillIds(decision.rejectedSkillIds());
        List<String> skillIds = mergeHints(request, decision.acceptedSkillIds());
        if (sink != null) {
            sink.accept(AgentStreamEvent.builder()
                    .type(AgentStreamEvent.Type.ROUTE)
                    .sessionId(request.getConversationId())
                    .skillIds(skillIds)
                    .rejectedSkillIds(decision.rejectedSkillIds())
                    .build());
        }

        BoundedToolCallAdvisor.bindTrace(trace);
        String text;
        try {
            text = buildToolChatSpec(request, skillIds).call().content();
            if (controlTools != null) {
                List<String> plan = controlTools.consumePlan();
                if (plan != null && !plan.isEmpty()) {
                    trace.setPlan(plan);
                }
            }
            if (text == null || text.isBlank()) {
                text = "我已处理你的请求，但模型没有返回文本。";
            }
        } catch (Exception e) {
            log.warn("[TwoStageAgentExecutor] execute failed: {}", e.getMessage());
            text = "Agent 执行失败：" + e.getMessage();
            if (sink != null) {
                sink.accept(AgentStreamEvent.builder()
                        .type(AgentStreamEvent.Type.ERROR)
                        .sessionId(request.getConversationId())
                        .error(e.getMessage())
                        .build());
            }
        } finally {
            BoundedToolCallAdvisor.clearTrace();
        }

        emitToolSpans(sink, request, trace);

        boolean truncated = trace.getTruncateReason() != null;
        boolean reflect = request.isReflectOnTruncate() && properties.isReflectOnTruncate() && truncated;
        if (reflect) {
            text = reflectWithoutTools(request, text);
            trace.markReflected();
        }

        if (sink != null && text != null) {
            emitTextDeltas(sink, request.getConversationId(), text);
        }

        AgentTurn turn = AgentTurn.builder()
                .text(text)
                .skillIds(skillIds)
                .toolRounds(trace.effectiveToolRounds())
                .truncated(truncated)
                .reflected(trace.isReflected())
                .depth(request.getDepth())
                .trace(trace)
                .build();
        emitDone(sink, request, turn);
        return turn;
    }

    private void emitToolSpans(Consumer<AgentStreamEvent> sink, ChatRequest request, AgentTrace trace) {
        if (sink == null || trace.getToolSpans() == null) {
            return;
        }
        for (AgentTrace.ToolSpan span : trace.getToolSpans()) {
            sink.accept(AgentStreamEvent.builder()
                    .type(AgentStreamEvent.Type.TOOL_CALL)
                    .sessionId(request.getConversationId())
                    .toolName(span.toolName())
                    .build());
            sink.accept(AgentStreamEvent.builder()
                    .type(AgentStreamEvent.Type.TOOL_RESULT)
                    .sessionId(request.getConversationId())
                    .toolName(span.toolName())
                    .ok(span.ok())
                    .latencyMs(span.latencyMs())
                    .error(span.error())
                    .build());
        }
    }

    private void emitTextDeltas(Consumer<AgentStreamEvent> sink, String sessionId, String text) {
        int chunk = 48;
        for (int i = 0; i < text.length(); i += chunk) {
            String delta = text.substring(i, Math.min(text.length(), i + chunk));
            sink.accept(AgentStreamEvent.builder()
                    .type(AgentStreamEvent.Type.TEXT_DELTA)
                    .sessionId(sessionId)
                    .delta(delta)
                    .build());
        }
    }

    private void emitDone(Consumer<AgentStreamEvent> sink, ChatRequest request, AgentTurn turn) {
        if (sink == null) {
            return;
        }
        List<Map<String, Object>> spans = new ArrayList<>();
        if (turn.getTrace() != null && turn.getTrace().getToolSpans() != null) {
            for (AgentTrace.ToolSpan span : turn.getTrace().getToolSpans()) {
                Map<String, Object> row = new HashMap<>();
                row.put("round", span.round());
                row.put("toolName", span.toolName());
                row.put("ok", span.ok());
                row.put("error", span.error());
                row.put("latencyMs", span.latencyMs());
                spans.add(row);
            }
        }
        sink.accept(AgentStreamEvent.builder()
                .type(AgentStreamEvent.Type.DONE)
                .sessionId(request.getConversationId())
                .skillIds(turn.getSkillIds())
                .rejectedSkillIds(turn.getTrace() != null ? turn.getTrace().getRejectedSkillIds() : null)
                .text(turn.getText())
                .toolRounds(turn.getToolRounds())
                .truncated(turn.isTruncated())
                .reflected(turn.isReflected())
                .toolSpans(spans)
                .build());
    }

    private String reflectWithoutTools(ChatRequest request, String prior) {
        try {
            ChatClient client = resolveChatClient(request);
            List<Message> messages = new ArrayList<>();
            messages.add(new UserMessage(request.getUserMessage()));
            messages.add(new AssistantMessage(prior == null ? "" : prior));
            messages.add(new UserMessage("请仅基于以上内容给出最终完整中文回答，禁止调用工具。"));
            String out = client.prompt()
                    .system(properties.getExecutorSystemPrompt() + "\n当前为反思收束阶段，禁止调用工具。")
                    .messages(messages)
                    .call()
                    .content();
            return out == null || out.isBlank() ? prior : out;
        } catch (Exception e) {
            log.warn("[TwoStageAgentExecutor] reflect failed: {}", e.getMessage());
            return prior;
        }
    }

    private List<String> mergeHints(ChatRequest request, List<String> accepted) {
        Set<String> ids = new LinkedHashSet<>();
        if (request.getSkillHints() != null) {
            ids.addAll(request.getSkillHints());
        }
        if (accepted != null) {
            ids.addAll(accepted);
        }
        return new ArrayList<>(ids);
    }

    private ToolCallingManager tracingManager() {
        return new TracingToolCallingManager(toolCallingManager);
    }

    private ToolCallback[] mergeControlTools(ToolCallback[] business) {
        if (controlTools == null) {
            return business == null ? new ToolCallback[0] : business;
        }
        ToolCallback[] meta = controlTools.getToolCallbacks();
        if (business == null || business.length == 0) {
            return meta;
        }
        Set<String> names = new LinkedHashSet<>();
        List<ToolCallback> merged = new ArrayList<>();
        for (ToolCallback cb : business) {
            String name = cb.getToolDefinition().name();
            if (names.add(name)) {
                merged.add(cb);
            }
        }
        for (ToolCallback cb : meta) {
            String name = cb.getToolDefinition().name();
            if (names.add(name)) {
                merged.add(cb);
            }
        }
        return merged.toArray(ToolCallback[]::new);
    }

    private ChatClient resolveChatClient(ChatRequest request) {
        if (request.isUseMemory()) {
            return StringUtils.isBlank(request.getModelName())
                    ? chatClientRegistry.getExecutorDefaultClient()
                    : chatClientRegistry.getExecutorClient(request.getModelName());
        }
        return StringUtils.isBlank(request.getModelName())
                ? chatClientRegistry.getRouterDefaultClient()
                : chatClientRegistry.getRouterClient(request.getModelName());
    }

    private ChatClient.ChatClientRequestSpec applyConversationId(ChatClient.ChatClientRequestSpec spec, ChatRequest request) {
        if (request.isUseMemory() && StringUtils.isNotBlank(request.getConversationId())) {
            spec = spec.advisors(a -> a.param(ChatMemory.CONVERSATION_ID, request.getConversationId()));
        }
        return spec;
    }
}
