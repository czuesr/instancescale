package com.instancescale.mcp.client.core;

import com.instancescale.mcp.client.config.McpClientProperties;
import com.instancescale.mcp.client.config.McpConnectionProperties;
import com.instancescale.mcp.client.transport.ManagedMcpClient;
import com.instancescale.mcp.client.transport.McpClientManager;
import com.instancescale.mcp.client.transport.McpTransportType;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class McpRegistrationTest {

    @Test
    void registryReturnsCallbacksForKnownIdsOnly() {
        McpToolRegistry registry = new McpToolRegistry();
        Mcp mcp = Mcp.builder().mcpId("mcp:weather").name("天气").toolNames(List.of("getWeather")).toolCount(1)
                .source(McpSource.EXTERNAL).build();
        McpProvider provider = mock(McpProvider.class);
        ToolCallback callback = mock(ToolCallback.class);
        when(provider.getToolCallbacks()).thenReturn(new ToolCallback[]{callback});
        registry.register(mcp, provider);

        assertThat(registry.getToolsByMcpIds(List.of("mcp:weather"))).containsExactly(callback);
        assertThat(registry.getToolsByMcpIds(List.of("missing"))).isEmpty();
        assertThat(registry.getToolsByMcpIds(null)).isEmpty();
        assertThat(registry.listAll()).extracting(Mcp::getMcpId).containsExactly("mcp:weather");
    }

    @Test
    void registrarIndexesOnlyInitializedClientsAndKeepsTransportSource() {
        McpSyncClient pendingClient = mock(McpSyncClient.class);
        McpSyncClient httpClient = mock(McpSyncClient.class);
        McpSyncClient stdioClient = mock(McpSyncClient.class);
        McpSchema.Tool tool = McpSchema.Tool.builder().name("getWeather").description("查天气").build();
        McpSchema.ListToolsResult tools = new McpSchema.ListToolsResult(List.of(tool), null);
        when(httpClient.listTools()).thenReturn(tools);
        when(stdioClient.listTools()).thenReturn(tools);

        McpConnectionProperties http = new McpConnectionProperties();
        http.setTransport(McpTransportType.STREAMABLE_HTTP);
        http.setName("远程天气");
        http.setDescription("HTTP 天气");
        McpConnectionProperties stdio = new McpConnectionProperties();
        stdio.setTransport(McpTransportType.STDIO);
        stdio.setName("本地天气");

        Map<String, ManagedMcpClient> clients = new LinkedHashMap<>();
        clients.put("down", new ManagedMcpClient("down", http, pendingClient, false));
        clients.put("remote", new ManagedMcpClient("remote", http, httpClient, true));
        clients.put("local", new ManagedMcpClient("local", stdio, stdioClient, true));

        McpClientManager manager = new McpClientManager(new McpClientProperties()) {
            @Override
            public Map<String, ManagedMcpClient> getClients() {
                return clients;
            }
        };
        McpToolRegistry registry = new McpToolRegistry();
        new McpRegistrar(manager, registry).register();

        assertThat(registry.listAll()).extracting(Mcp::getMcpId, Mcp::getSource)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("mcp:remote", McpSource.EXTERNAL),
                        org.assertj.core.groups.Tuple.tuple("mcp:local", McpSource.LOCAL)
                );
        assertThat(registry.getMcp("mcp:remote")).get().extracting(Mcp::getToolNames)
                .isEqualTo(List.of("getWeather"));
        verify(pendingClient, never()).listTools();
    }
}
