package com.instancescale.aiskill.agent;

import com.instancescale.aiskill.annotation.ToolDefinition;
import com.instancescale.aiskill.config.AiSkillProperties;
import com.instancescale.aiskill.core.SkillCatalog;
import com.instancescale.aiskill.spi.ChatClientRegistry;
import com.instancescale.mcp.client.spi.McpContributor;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationContext;
import org.springframework.context.event.ContextRefreshedEvent;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ChatRouterTest {

    @Test
    void emptyCatalogSkipsTheModel() {
        SkillCatalog catalog = catalogWith();
        ChatClientRegistry clients = mock(ChatClientRegistry.class);
        ChatRouter router = new ChatRouter(clients, catalog, new AiSkillProperties());

        assertThat(router.route("有哪些工具", null)).isEmpty();
        verifyNoInteractions(clients);
    }

    @Test
    void parsesFencedSkillIdsAndIgnoresBlanks() {
        SkillCatalog catalog = catalogWith(new WeatherToolProvider(callback("getWeather")));
        ChatClient chatClient = chatClientReturning("""
                ```json
                {"skillIds":["", "weather"], "reason":"查天气"}
                ```
                """);
        ChatClientRegistry clients = mock(ChatClientRegistry.class);
        when(clients.getRouterClient("qwen")).thenReturn(chatClient);

        ChatRouter router = new ChatRouter(clients, catalog, new AiSkillProperties());

        assertThat(router.route("北京天气", "qwen")).containsExactly("weather");
        verify(clients).getRouterClient("qwen");
    }

    @Test
    void invalidRouterJsonYieldsNoSkills() {
        SkillCatalog catalog = catalogWith(new WeatherToolProvider(callback("getWeather")));
        ChatClient chatClient = chatClientReturning("我不确定");
        ChatClientRegistry clients = mock(ChatClientRegistry.class);
        when(clients.getRouterDefaultClient()).thenReturn(chatClient);

        ChatRouter router = new ChatRouter(clients, catalog, new AiSkillProperties());

        assertThat(router.route("你好", "  ")).isEmpty();
        verify(clients).getRouterDefaultClient();
    }

    @Test
    void rejectsSkillIdsOutsideCatalog() {
        SkillCatalog catalog = catalogWith(new WeatherToolProvider(callback("getWeather")));
        ChatClient chatClient = chatClientReturning(
                "{\"skillIds\":[\"weather\",\"hallucinated-skill\"],\"reason\":\"mix\"}");
        ChatClientRegistry clients = mock(ChatClientRegistry.class);
        when(clients.getRouterDefaultClient()).thenReturn(chatClient);

        ChatRouter router = new ChatRouter(clients, catalog, new AiSkillProperties());
        RouteDecision decision = router.routeDetailed("天气", null);

        assertThat(decision.acceptedSkillIds()).containsExactly("weather");
        assertThat(decision.rejectedSkillIds()).containsExactly("hallucinated-skill");
    }

    private static ChatClient chatClientReturning(String content) {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec spec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec call = mock(ChatClient.CallResponseSpec.class);
        when(chatClient.prompt()).thenReturn(spec);
        when(spec.system(anyString())).thenReturn(spec);
        when(spec.user(anyString())).thenReturn(spec);
        when(spec.call()).thenReturn(call);
        when(call.content()).thenReturn(content);
        return chatClient;
    }

    private static ToolCallback callback(String name) {
        ToolCallback callback = mock(ToolCallback.class);
        org.springframework.ai.tool.definition.ToolDefinition definition =
                mock(org.springframework.ai.tool.definition.ToolDefinition.class);
        when(definition.name()).thenReturn(name);
        when(callback.getToolDefinition()).thenReturn(definition);
        return callback;
    }

    private static SkillCatalog catalogWith(ToolCallbackProvider... providers) {
        ApplicationContext context = mock(ApplicationContext.class);
        Map<String, ToolCallbackProvider> beans = new java.util.LinkedHashMap<>();
        for (int i = 0; i < providers.length; i++) {
            beans.put("provider-" + i, providers[i]);
        }
        when(context.getBeansOfType(ToolCallbackProvider.class)).thenReturn(beans);
        @SuppressWarnings("unchecked")
        ObjectProvider<McpContributor> mcp = mock(ObjectProvider.class);
        SkillCatalog catalog = new SkillCatalog(context, mcp);
        catalog.init(new ContextRefreshedEvent(context));
        return catalog;
    }

    @ToolDefinition(id = "weather", name = "天气", description = "查询天气")
    static final class WeatherToolProvider implements ToolCallbackProvider {
        private final ToolCallback callback;

        WeatherToolProvider(ToolCallback callback) {
            this.callback = callback;
        }

        @Override
        public ToolCallback[] getToolCallbacks() {
            return new ToolCallback[]{callback};
        }
    }
}
