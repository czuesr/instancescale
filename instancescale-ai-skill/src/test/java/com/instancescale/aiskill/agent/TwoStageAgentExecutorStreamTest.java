package com.instancescale.aiskill.agent;

import com.instancescale.aiskill.config.AiSkillProperties;
import com.instancescale.aiskill.core.SkillProviderRegistry;
import com.instancescale.aiskill.spi.ChatClientRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.model.tool.ToolCallingManager;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * executeStream 至少吐出 route → done（无工具时无 tool 事件）。
 */
class TwoStageAgentExecutorStreamTest {

    @Test
    void streamEmitsRouteAndDone() {
        ChatRouter router = mock(ChatRouter.class);
        when(router.routeDetailed(anyString(), any())).thenReturn(
                new RouteDecision(List.of("demo"), List.of("hallucinated"), "{}"));

        SkillProviderRegistry registry = mock(SkillProviderRegistry.class);
        when(registry.getToolCallbacksBySkillIds(any())).thenReturn(new org.springframework.ai.tool.ToolCallback[0]);

        ChatClient.CallResponseSpec call = mock(ChatClient.CallResponseSpec.class);
        when(call.content()).thenReturn("你好世界");
        ChatClient.ChatClientRequestSpec spec = mock(ChatClient.ChatClientRequestSpec.class);
        when(spec.system(anyString())).thenReturn(spec);
        when(spec.user(anyString())).thenReturn(spec);
        when(spec.call()).thenReturn(call);
        ChatClient client = mock(ChatClient.class);
        when(client.prompt()).thenReturn(spec);

        ChatClientRegistry clients = mock(ChatClientRegistry.class);
        when(clients.getRouterDefaultClient()).thenReturn(client);
        when(clients.getExecutorDefaultClient()).thenReturn(client);

        TwoStageAgentExecutor executor = new TwoStageAgentExecutor(
                router, registry, clients, mock(ToolCallingManager.class), new AiSkillProperties());

        List<AgentStreamEvent> events = new ArrayList<>();
        executor.executeStream(ChatRequest.builder()
                .userMessage("hi")
                .conversationId("s1")
                .build(), events::add);

        assertThat(events).extracting(AgentStreamEvent::getType)
                .contains(AgentStreamEvent.Type.ROUTE, AgentStreamEvent.Type.TEXT_DELTA, AgentStreamEvent.Type.DONE);
        assertThat(events.get(0).getRejectedSkillIds()).containsExactly("hallucinated");
        AgentStreamEvent done = events.stream().filter(e -> e.getType() == AgentStreamEvent.Type.DONE).findFirst().orElseThrow();
        assertThat(done.getText()).isEqualTo("你好世界");
    }
}
