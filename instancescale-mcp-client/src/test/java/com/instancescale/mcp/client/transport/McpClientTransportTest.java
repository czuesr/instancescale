package com.instancescale.mcp.client.transport;

import com.instancescale.mcp.client.config.McpClientProperties;
import com.instancescale.mcp.client.config.McpConnectionProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class McpClientTransportTest {

    @Test
    void buildIdHonorsPrefix() {
        McpClientProperties properties = new McpClientProperties();
        McpClientManager manager = new McpClientManager(properties);

        assertThat(manager.buildId("weather")).isEqualTo("mcp:weather");
        properties.setMcpIdPrefix("skill");
        assertThat(manager.buildId("weather")).isEqualTo("skill:weather");
        properties.setMcpIdPrefix("mcp:");
        assertThat(manager.buildId("weather")).isEqualTo("mcp:weather");
        properties.setMcpIdPrefix("");
        assertThat(manager.buildId("weather")).isEqualTo("weather");
        properties.setMcpIdPrefix(null);
        assertThat(manager.buildId("weather")).isEqualTo("weather");
    }

    @Test
    void disabledOrInvalidConnectionsDoNotStartAProcess() {
        McpClientProperties properties = new McpClientProperties();
        McpConnectionProperties disabled = new McpConnectionProperties();
        disabled.setEnabled(false);
        disabled.setTransport(McpTransportType.STDIO);
        McpConnectionProperties broken = new McpConnectionProperties();
        broken.setTransport(McpTransportType.STDIO);
        properties.getConnections().put("off", disabled);
        properties.getConnections().put("broken", broken);

        McpClientManager manager = new McpClientManager(properties);
        manager.initialize();

        assertThat(manager.getClients()).isEmpty();
    }

    @Test
    void missingTransportSettingsFailBeforeConnect() {
        McpClientFactory factory = new McpClientFactory(new McpClientProperties());

        McpConnectionProperties stdio = new McpConnectionProperties();
        stdio.setTransport(McpTransportType.STDIO);
        assertThatThrownBy(() -> factory.create("local", stdio))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("command");

        McpConnectionProperties sse = new McpConnectionProperties();
        sse.setTransport(McpTransportType.SSE);
        sse.setUrl(" ");
        assertThatThrownBy(() -> factory.create("sse", sse))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("url");

        McpConnectionProperties http = new McpConnectionProperties();
        http.setTransport(McpTransportType.STREAMABLE_HTTP);
        http.setUrl(null);
        assertThatThrownBy(() -> factory.create("http", http))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("url");
    }
}
