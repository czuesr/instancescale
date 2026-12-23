package com.instancescale.aiskill.agent;

import com.instancescale.aiskill.config.AiSkillProperties;
import com.instancescale.aiskill.core.SkillProviderRegistry;
import com.instancescale.aiskill.spi.ChatClientRegistry;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.ToolCallback;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TwoStageAgentExecutorTest {

    @Test
    void noMatchingSkillUsesRouterClientWithoutTools() {
        ChatRouter router = mock(ChatRouter.class);
        when(router.routeDetailed("hi", null)).thenReturn(RouteDecision.empty());
        SkillProviderRegistry providers = mock(SkillProviderRegistry.class);
        when(providers.getToolCallbacksBySkillIds(List.of())).thenReturn(new ToolCallback[0]);

        ChatClient routerClient = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec spec = fluentSpec();
        when(routerClient.prompt()).thenReturn(spec);
        ChatClientRegistry clients = mock(ChatClientRegistry.class);
        when(clients.getRouterDefaultClient()).thenReturn(routerClient);

        TwoStageAgentExecutor executor = executor(router, providers, clients);
        ChatRequest request = ChatRequest.builder().userMessage("hi").build();

        assertThat(executor.buildToolChatSpec(request)).isSameAs(spec);
        verify(clients).getRouterDefaultClient();
        verify(spec).user("hi");
        verify(spec, never()).toolCallbacks(any(ToolCallback[].class));
    }

    @Test
    void memoryRequestUsesExecutorClientAndConversationId() {
        ChatRouter router = mock(ChatRouter.class);
        when(router.routeDetailed("hi", "qwen"))
                .thenReturn(new RouteDecision(List.of("weather"), List.of(), null));
        ToolCallback callback = mock(ToolCallback.class);
        when(callback.getToolDefinition()).thenReturn(
                org.springframework.ai.tool.definition.ToolDefinition.builder()
                        .name("getWeather")
                        .description("d")
                        .inputSchema("{}")
                        .build());
        SkillProviderRegistry providers = mock(SkillProviderRegistry.class);
        when(providers.getToolCallbacksBySkillIds(List.of("weather"))).thenReturn(new ToolCallback[]{callback});

        ChatClient executorClient = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec spec = fluentSpec();
        when(executorClient.prompt()).thenReturn(spec);
        ChatClientRegistry clients = mock(ChatClientRegistry.class);
        when(clients.getExecutorClient("qwen")).thenReturn(executorClient);

        TwoStageAgentExecutor executor = executor(router, providers, clients);
        ChatRequest request = ChatRequest.builder()
                .userMessage("hi")
                .modelName("qwen")
                .useMemory(true)
                .conversationId("c-1")
                .build();

        assertThat(executor.buildToolChatSpec(request)).isSameAs(spec);
        verify(clients).getExecutorClient("qwen");
        verify(spec).toolCallbacks(any(ToolCallback[].class));
        verify(spec).advisors(any(BoundedToolCallAdvisor.class));
    }

    @Test
    void applyToolsAppendsCallbacksOntoExistingSpec() {
        ChatRouter router = mock(ChatRouter.class);
        when(router.routeDetailed("hi", null))
                .thenReturn(new RouteDecision(List.of("weather"), List.of(), null));
        ToolCallback callback = mock(ToolCallback.class);
        when(callback.getToolDefinition()).thenReturn(
                org.springframework.ai.tool.definition.ToolDefinition.builder()
                        .name("getWeather")
                        .description("d")
                        .inputSchema("{}")
                        .build());
        SkillProviderRegistry providers = mock(SkillProviderRegistry.class);
        when(providers.getToolCallbacksBySkillIds(List.of("weather"))).thenReturn(new ToolCallback[]{callback});
        ChatClient.ChatClientRequestSpec spec = fluentSpec();

        ChatClient.ChatClientRequestSpec result = executor(router, providers, mock(ChatClientRegistry.class))
                .applyTools(spec, "hi", null);

        assertThat(result).isSameAs(spec);
        verify(spec).toolCallbacks(any(ToolCallback[].class));
    }

    private static TwoStageAgentExecutor executor(ChatRouter router,
                                                  SkillProviderRegistry providers,
                                                  ChatClientRegistry clients) {
        return new TwoStageAgentExecutor(router, providers, clients, mock(ToolCallingManager.class), new AiSkillProperties());
    }

    private static ChatClient.ChatClientRequestSpec fluentSpec() {
        Answer<Object> answer = invocation -> {
            if (ChatClient.ChatClientRequestSpec.class.isAssignableFrom(invocation.getMethod().getReturnType())) {
                return invocation.getMock();
            }
            return null;
        };
        return mock(ChatClient.ChatClientRequestSpec.class, answer);
    }
}
