package com.instancescale.mcp.client.transport;

import com.instancescale.mcp.client.config.McpClientProperties;
import com.instancescale.mcp.client.config.McpConnectionProperties;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientSseClientTransport;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpClientTransport;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

/**
 * MCP 客户端工厂：按传输类型创建 McpSyncClient 实例。
 *
 * <p>MCP 协议连接创建的核心逻辑：根据配置的传输类型（STDIO/SSE/STREAMABLE_HTTP）
 * 创建对应的 McpClientTransport，再构建 McpSyncClient。</p>
 *
 * <p>三种传输类型的创建逻辑：</p>
 * <ul>
 *   <li>STDIO：通过 ServerParameters 启动子进程，通过 stdin/stdout 通信；</li>
 *   <li>SSE：通过 HttpClientSseClientTransport 连接远程 MCP Server 的 SSE 端点；</li>
 *   <li>STREAMABLE_HTTP：通过 HttpClientStreamableHttpTransport 连接远程 MCP Server。</li>
 * </ul>
 *
 * <p>所有客户端统一配置：请求超时时间、客户端信息（instancescale-mcp-client/1.0.0）。</p>
 */
@Slf4j
public class McpClientFactory {

    private final McpClientProperties clientProperties;

    public McpClientFactory(McpClientProperties clientProperties) {
        this.clientProperties = clientProperties;
    }

    public McpSyncClient create(String connectionName, McpConnectionProperties connection) {
        return switch (connection.getTransport()) {
            case STDIO -> createStdioClient(connectionName, connection);
            case SSE -> createSseClient(connectionName, connection);
            case STREAMABLE_HTTP -> createStreamableHttpClient(connectionName, connection);
        };
    }

    private McpSyncClient createStdioClient(String connectionName, McpConnectionProperties connection) {
        if (!StringUtils.hasText(connection.getCommand())) {
            throw new IllegalArgumentException("stdio 连接 [" + connectionName + "] 缺少 command 配置");
        }
        ServerParameters.Builder paramsBuilder = ServerParameters.builder(connection.getCommand());
        if (!connection.getArgs().isEmpty()) {
            paramsBuilder.args(connection.getArgs().toArray(new String[0]));
        }
        connection.getEnv().forEach(paramsBuilder::addEnvVar);
        StdioClientTransport transport = new StdioClientTransport(paramsBuilder.build(), McpJsonDefaults.getMapper());
        return buildClient(connectionName, transport);
    }

    private McpSyncClient createSseClient(String connectionName, McpConnectionProperties connection) {
        String origin = resolveSseOrigin(connection.getUrl(), connectionName);
        HttpClientSseClientTransport.Builder builder = HttpClientSseClientTransport.builder(origin)
                .clientBuilder(HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS));
        if (StringUtils.hasText(connection.getSseEndpoint())) {
            builder.sseEndpoint(connection.getSseEndpoint());
        }
        applyHeaders(builder, connection.getHeaders());
        return buildClient(connectionName, builder.build());
    }

    private McpSyncClient createStreamableHttpClient(String connectionName, McpConnectionProperties connection) {
        if (!StringUtils.hasText(connection.getUrl())) {
            throw new IllegalArgumentException("streamable-http 连接 [" + connectionName + "] 缺少 url 配置");
        }
        URI uri = URI.create(connection.getUrl().trim());
        String origin = uri.getScheme() + "://" + uri.getHost() + (uri.getPort() != -1 ? ":" + uri.getPort() : "");
        String endpoint = StringUtils.hasText(uri.getPath()) && !"/".equals(uri.getPath())
                ? uri.getPath()
                : connection.getEndpoint();
        HttpClientStreamableHttpTransport.Builder builder = HttpClientStreamableHttpTransport.builder(origin)
                .endpoint(endpoint)
                .clientBuilder(HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS));
        applyHeaders(builder, connection.getHeaders());
        log.info("[McpClientFactory] streamable-http 连接 [{}]: origin={}, endpoint={}", connectionName, origin, endpoint);
        return buildClient(connectionName, builder.build());
    }

    private McpSyncClient buildClient(String connectionName, McpClientTransport transport) {
        return McpClient.sync(transport)
                .requestTimeout(Duration.ofSeconds(clientProperties.getRequestTimeoutSeconds()))
                .clientInfo(new McpSchema.Implementation("instancescale-mcp-client", "1.0.0"))
                .build();
    }

    private void applyHeaders(HttpClientSseClientTransport.Builder builder, Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) {
            return;
        }
        builder.httpRequestCustomizer((request, method, uri, body, context) -> headers.forEach(request::header));
    }

    private void applyHeaders(HttpClientStreamableHttpTransport.Builder builder, Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) {
            return;
        }
        builder.httpRequestCustomizer((request, method, uri, body, context) -> headers.forEach(request::header));
    }

    private String resolveSseOrigin(String url, String connectionName) {
        if (!StringUtils.hasText(url)) {
            throw new IllegalArgumentException("sse 链接 [" + connectionName + "] 缺少 url 配置");
        }
        URI uri = URI.create(url.trim());
        return uri.getScheme() + "://" + uri.getHost() + (uri.getPort() != -1 ? ":" + uri.getPort() : "");
    }
}