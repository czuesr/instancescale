package com.instancescale.aiskill.agent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.model.tool.ToolCallingManager;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class BoundedToolCallAdvisorTest {

    @AfterEach
    void cleanup() {
        BoundedToolCallAdvisor.clearTrace();
    }

    @Test
    void capsToolRoundsAndRecordsTrace() throws Exception {
        AgentTrace trace = new AgentTrace();
        BoundedToolCallAdvisor.bindTrace(trace);
        BoundedToolCallAdvisor advisor = new BoundedToolCallAdvisor(mock(ToolCallingManager.class), 2);

        ChatClientResponse withTools = responseWithAssistantToolCall();
        Method doAfter = BoundedToolCallAdvisor.class.getDeclaredMethod(
                "doAfterCall", ChatClientResponse.class, CallAdvisorChain.class);
        doAfter.setAccessible(true);

        CallAdvisorChain chain = mock(CallAdvisorChain.class);
        ChatClientResponse round1 = (ChatClientResponse) doAfter.invoke(advisor, withTools, chain);
        assertThat(round1.chatResponse().hasToolCalls()).isTrue();
        assertThat(trace.getToolRounds()).hasSize(1);

        ChatClientResponse round2 = (ChatClientResponse) doAfter.invoke(advisor, withTools, chain);
        assertThat(round2.chatResponse().hasToolCalls()).isFalse();
        assertThat(round2.chatResponse().getResult().getOutput().getText()).contains("最大工具调用轮次");
        assertThat(trace.getTruncateReason()).contains("maxToolRounds=2");
        assertThat(trace.getToolRounds()).hasSize(2);
    }

    private static ChatClientResponse responseWithAssistantToolCall() {
        AssistantMessage.ToolCall toolCall = new AssistantMessage.ToolCall("1", "function", "searchVideos", "{}");
        AssistantMessage assistant = AssistantMessage.builder()
                .content("calling")
                .properties(Map.of())
                .toolCalls(List.of(toolCall))
                .build();
        ChatResponse chatResponse = ChatResponse.builder()
                .generations(List.of(new Generation(assistant)))
                .build();
        assertThat(chatResponse.hasToolCalls()).isTrue();
        return ChatClientResponse.builder().chatResponse(chatResponse).context(Map.of()).build();
    }
}
