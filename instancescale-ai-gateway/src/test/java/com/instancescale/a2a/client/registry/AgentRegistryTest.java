package com.instancescale.a2a.client.registry;

import com.instancescale.a2a.client.client.A2aClient;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AgentRegistryTest {

    @Test
    void summaryUsesAgentCardNameAndSkills() {
        A2aClient client = mock(A2aClient.class);
        when(client.getAgentCard("http://weather")).thenReturn(Map.of(
                "name", "weather",
                "description", "天气服务",
                "skills", List.of(Map.of("id", "forecast", "name", "预报", "description", "查预报"))
        ));
        AgentRegistry registry = new AgentRegistry(client);

        registry.register("http://weather");

        assertThat(registry.getAgent("weather").url()).isEqualTo("http://weather");
        assertThat(registry.buildAgentsSummary())
                .contains("## weather")
                .contains("http://weather")
                .contains("[forecast]")
                .contains("查预报");
    }

    @Test
    void cardWithoutNameIsRejected() {
        A2aClient client = mock(A2aClient.class);
        when(client.getAgentCard("http://broken")).thenReturn(Map.of("description", "no name"));
        AgentRegistry registry = new AgentRegistry(client);

        assertThatThrownBy(() -> registry.register("http://broken"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("name");
    }

    @Test
    void unregisterUrlRemovesOnlyThatAgent() {
        A2aClient client = mock(A2aClient.class);
        when(client.getAgentCard("http://weather")).thenReturn(Map.of("name", "weather"));
        when(client.getAgentCard("http://report")).thenReturn(Map.of("name", "report"));
        AgentRegistry registry = new AgentRegistry(client);
        registry.register("http://weather");
        registry.register("http://report");

        registry.unregisterUrl("http://weather/");

        assertThat(registry.getAgent("weather")).isNull();
        assertThat(registry.getAgent("report").url()).isEqualTo("http://report");
        assertThat(registry.containsUrl("http://report")).isTrue();
    }
}
