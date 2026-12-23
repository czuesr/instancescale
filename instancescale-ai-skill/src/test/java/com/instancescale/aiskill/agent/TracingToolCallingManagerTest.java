package com.instancescale.aiskill.agent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TracingToolCallingManagerTest {

    @AfterEach
    void cleanup() {
        BoundedToolCallAdvisor.clearTrace();
    }

    @Test
    void recordsToolSpanFromToolResultJson() {
        AgentTrace trace = new AgentTrace();
        BoundedToolCallAdvisor.bindTrace(trace);

        ToolResponseMessage.ToolResponse response =
                new ToolResponseMessage.ToolResponse("1", "recommendVideos",
                        "{\"ok\":false,\"error\":\"暂无推荐\"}");
        ToolResponseMessage toolMessage = ToolResponseMessage.builder()
                .responses(List.of(response))
                .build();

        ToolExecutionResult result = mock(ToolExecutionResult.class);
        when(result.conversationHistory()).thenReturn(List.of(toolMessage));

        ToolCallingManager delegate = mock(ToolCallingManager.class);
        when(delegate.executeToolCalls(any(), any())).thenReturn(result);

        new TracingToolCallingManager(delegate)
                .executeToolCalls(mock(Prompt.class), mock(ChatResponse.class));

        assertThat(trace.getToolSpans()).hasSize(1);
        AgentTrace.ToolSpan span = trace.getToolSpans().get(0);
        assertThat(span.toolName()).isEqualTo("recommendVideos");
        assertThat(span.ok()).isFalse();
        assertThat(span.error()).isEqualTo("暂无推荐");
        assertThat(span.latencyMs()).isGreaterThanOrEqualTo(0);
    }
}
