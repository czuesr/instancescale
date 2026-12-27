package com.instancescale.a2a.client.nacos;

import com.alibaba.nacos.api.naming.pojo.Instance;
import com.instancescale.a2a.client.client.A2aClient;
import com.instancescale.a2a.client.config.GatewayProperties;
import com.instancescale.a2a.client.registry.AgentRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GatewayNacosDiscoveryTest {

    @Test
    void syncRegistersHealthyInstanceAndRemovesItWhenGone() {
        A2aClient client = mock(A2aClient.class);
        when(client.getAgentCard("http://127.0.0.1:8081")).thenReturn(Map.of(
                "name", "echo-agent",
                "description", "echo"
        ));
        AgentRegistry registry = new AgentRegistry(client);
        GatewayNacosDiscovery discovery = new GatewayNacosDiscovery(registry, new GatewayProperties());

        Instance instance = new Instance();
        instance.setIp("127.0.0.1");
        instance.setPort(8081);
        instance.setHealthy(true);
        instance.setEnabled(true);
        instance.setMetadata(Map.of("url", "http://127.0.0.1:8081"));

        discovery.sync("echo-agent", List.of(instance));
        assertThat(registry.getAgent("echo-agent").url()).isEqualTo("http://127.0.0.1:8081");

        discovery.sync("echo-agent", List.of());
        assertThat(registry.getAgent("echo-agent")).isNull();
    }
}
