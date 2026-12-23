package com.instancescale.a2a.client.runner;

import com.instancescale.a2a.client.config.GatewayProperties;
import com.instancescale.a2a.client.registry.AgentRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class AgentRegistrarTest {

    @Test
    void blankUrlsAreSkipped() {
        AgentRegistry registry = mock(AgentRegistry.class);
        GatewayProperties properties = new GatewayProperties();
        GatewayProperties.AgentConfig blank = new GatewayProperties.AgentConfig();
        GatewayProperties.AgentConfig namedOnly = new GatewayProperties.AgentConfig();
        namedOnly.setName("ignored-name");
        namedOnly.setUrl("   ");
        GatewayProperties.AgentConfig weather = new GatewayProperties.AgentConfig();
        weather.setName("config-name-is-not-the-key");
        weather.setUrl("http://weather");
        properties.setAgents(List.of(blank, namedOnly, weather));

        new AgentRegistrar(registry, properties).run(mock(ApplicationArguments.class));

        verify(registry).register("http://weather");
        verify(registry, never()).register("   ");
        verify(registry, never()).register("config-name-is-not-the-key");
    }
}
