package com.instancescale.aiskill.core;

import com.instancescale.aiskill.annotation.ToolDefinition;
import com.instancescale.aiskill.tools.MetaToolProvider;
import com.instancescale.mcp.client.core.Mcp;
import com.instancescale.mcp.client.core.McpSource;
import com.instancescale.mcp.client.spi.McpContributor;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationContext;
import org.springframework.context.event.ContextRefreshedEvent;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SkillCatalogTest {

    @Test
    void initRegistersLocalAndMcpSkills() {
        ToolCallback callback = mock(ToolCallback.class);
        org.springframework.ai.tool.definition.ToolDefinition definition =
                mock(org.springframework.ai.tool.definition.ToolDefinition.class);
        when(definition.name()).thenReturn("getWeather");
        when(callback.getToolDefinition()).thenReturn(definition);

        ApplicationContext context = mock(ApplicationContext.class);
        when(context.getBeansOfType(ToolCallbackProvider.class))
                .thenReturn(Map.of("weather", new WeatherToolProvider(callback)));

        McpContributor contributor = mock(McpContributor.class);
        when(contributor.listAllSkills()).thenReturn(List.of(Mcp.builder()
                .mcpId("mcp:forecast")
                .name("预报")
                .description("远程预报")
                .toolNames(List.of("forecast"))
                .toolCount(1)
                .source(McpSource.EXTERNAL)
                .build()));
        @SuppressWarnings("unchecked")
        ObjectProvider<McpContributor> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(contributor);

        SkillCatalog catalog = new SkillCatalog(context, provider);
        catalog.init(new ContextRefreshedEvent(context));

        assertThat(catalog.listAll()).extracting(Skill::getSkillId)
                .containsExactlyInAnyOrder("weather", "mcp:forecast");
        assertThat(catalog.getSkillById("weather")).get()
                .extracting(Skill::getSource, Skill::getToolCount)
                .containsExactly(SkillSource.LOCAL, 1);
        assertThat(catalog.getSkillById("mcp:forecast")).get()
                .extracting(Skill::getSource)
                .isEqualTo(SkillSource.MCP);

        @SuppressWarnings("unchecked")
        ObjectProvider<SkillCatalog> catalogProvider = mock(ObjectProvider.class);
        when(catalogProvider.getObject()).thenReturn(catalog);
        var catalogResult = new MetaToolProvider(catalogProvider).listAllTools();
        assertThat(catalogResult.ok()).isTrue();
        assertThat(catalogResult.data().toString()).contains("weather").contains("mcp:forecast");
    }

    @Test
    void childContextDoesNotRegisterTwice() {
        ApplicationContext parent = mock(ApplicationContext.class);
        ApplicationContext child = mock(ApplicationContext.class);
        when(child.getParent()).thenReturn(parent);
        @SuppressWarnings("unchecked")
        ObjectProvider<McpContributor> provider = mock(ObjectProvider.class);

        SkillCatalog catalog = new SkillCatalog(child, provider);
        catalog.init(new ContextRefreshedEvent(child));

        assertThat(catalog.listAll()).isEmpty();
        verify(child, never()).getBeansOfType(ToolCallbackProvider.class);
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
