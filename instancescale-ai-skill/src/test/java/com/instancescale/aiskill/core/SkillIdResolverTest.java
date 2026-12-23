package com.instancescale.aiskill.core;

import com.instancescale.aiskill.annotation.ToolDefinition;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallbackProvider;

import static org.assertj.core.api.Assertions.assertThat;

class SkillIdResolverTest {

    @Test
    void annotationWinsOverClassName() {
        WeatherToolProvider provider = new WeatherToolProvider();

        assertThat(SkillIdResolver.resolveSkillId(provider)).isEqualTo("weather");
        assertThat(SkillIdResolver.resolveSkillName(provider)).isEqualTo("天气查询");
        assertThat(SkillIdResolver.resolveSkillDescription(provider)).isEqualTo("查询城市天气");
        assertThat(SkillIdResolver.resolveSkillSource(provider)).isEqualTo(SkillSource.LOCAL);
    }

    @Test
    void classNameDropsToolProviderSuffix() {
        ProductToolProvider provider = new ProductToolProvider();

        assertThat(SkillIdResolver.resolveSkillId(provider)).isEqualTo("product");
        assertThat(SkillIdResolver.resolveSkillName(provider)).isEqualTo("product");
        assertThat(SkillIdResolver.resolveSkillDescription(provider)).contains("product");
        assertThat(SkillIdResolver.resolveSkillSource(provider)).isEqualTo(SkillSource.LOCAL);
    }

    @Test
    void classNamedToolFallsBackToPrefixedId() {
        assertThat(SkillIdResolver.resolveSkillId(new Tool())).isEqualTo("skill_Tool");
    }

    @Test
    void annotatedSourceIsHonored() {
        assertThat(SkillIdResolver.resolveSkillId(new RemoteToolProvider())).isEqualTo("remote");
        assertThat(SkillIdResolver.resolveSkillSource(new RemoteToolProvider())).isEqualTo(SkillSource.MCP);
    }

    @ToolDefinition(id = "weather", name = "天气查询", description = "查询城市天气")
    static final class WeatherToolProvider implements ToolCallbackProvider {
        @Override
        public org.springframework.ai.tool.ToolCallback[] getToolCallbacks() {
            return new org.springframework.ai.tool.ToolCallback[0];
        }
    }

    static final class ProductToolProvider implements ToolCallbackProvider {
        @Override
        public org.springframework.ai.tool.ToolCallback[] getToolCallbacks() {
            return new org.springframework.ai.tool.ToolCallback[0];
        }
    }

    static final class Tool implements ToolCallbackProvider {
        @Override
        public org.springframework.ai.tool.ToolCallback[] getToolCallbacks() {
            return new org.springframework.ai.tool.ToolCallback[0];
        }
    }

    @ToolDefinition(source = SkillSource.MCP)
    static final class RemoteToolProvider implements ToolCallbackProvider {
        @Override
        public org.springframework.ai.tool.ToolCallback[] getToolCallbacks() {
            return new org.springframework.ai.tool.ToolCallback[0];
        }
    }
}
