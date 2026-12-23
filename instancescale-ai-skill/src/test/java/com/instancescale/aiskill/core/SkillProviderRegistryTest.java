package com.instancescale.aiskill.core;

import com.instancescale.aiskill.annotation.ToolDefinition;
import com.instancescale.mcp.client.core.McpToolRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationContext;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SkillProviderRegistryTest {

    @Test
    void loadsOnlyRequestedSkillCallbacks() {
        ToolCallback weather = mock(ToolCallback.class);
        ToolCallback order = mock(ToolCallback.class);
        ApplicationContext context = mock(ApplicationContext.class);
        when(context.getBeansOfType(ToolCallbackProvider.class)).thenReturn(Map.of(
                "weather", new WeatherTools(weather),
                "order", new OrderTools(order)
        ));
        @SuppressWarnings("unchecked")
        ObjectProvider<McpToolRegistry> mcpTools = mock(ObjectProvider.class);

        SkillProviderRegistry registry = new SkillProviderRegistry(context, mcpTools);
        registry.afterSingletonsInstantiated();

        assertThat(registry.getToolCallbacksBySkillIds(List.of("weather"))).containsExactly(weather);
        assertThat(registry.getToolCallbacksBySkillIds(List.of("weather", "missing", "order")))
                .containsExactly(weather, order);
        assertThat(registry.getToolCallbacksBySkillIds(List.of("missing"))).isEmpty();
        assertThat(registry.getToolCallbacksBySkillIds(null)).isEmpty();
        assertThat(registry.getToolCallbacksBySkillIds(List.of())).isEmpty();
    }

    @ToolDefinition(id = "weather", name = "天气", description = "查询天气")
    static final class WeatherTools implements ToolCallbackProvider {
        private final ToolCallback callback;

        WeatherTools(ToolCallback callback) {
            this.callback = callback;
        }

        @Override
        public ToolCallback[] getToolCallbacks() {
            return new ToolCallback[]{callback};
        }
    }

    @ToolDefinition(id = "order", name = "订单", description = "查询订单")
    static final class OrderTools implements ToolCallbackProvider {
        private final ToolCallback callback;

        OrderTools(ToolCallback callback) {
            this.callback = callback;
        }

        @Override
        public ToolCallback[] getToolCallbacks() {
            return new ToolCallback[]{callback};
        }
    }
}
