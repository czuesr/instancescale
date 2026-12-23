package com.instancescale.mcp.client.transport;

import com.instancescale.mcp.client.config.McpConnectionProperties;
import io.modelcontextprotocol.client.McpSyncClient;
import lombok.Getter;

/**
 * 托管的 MCP 连接实例：封装 McpSyncClient 及其元信息。
 *
 * <p>MCP 连接生命周期管理的核心数据结构：</p>
 * <ul>
 *   <li>connectionName：连接名称（配置 key）；</li>
 *   <li>connection：连接配置属性（传输类型、URL、环境变量等）；</li>
 *   <li>client：MCP 同步客户端实例（McpSyncClient）；</li>
 *   <li>initialized：是否已初始化（initialize() 调用成功后为 true）。</li>
 * </ul>
 *
 * <p>McpClientManager 管理所有 ManagedMcpClient 的生命周期（创建、查询、销毁）。</p>
 */
@Getter
public class ManagedMcpClient {

    private final String connectionName;
    private final McpConnectionProperties connection;
    private final McpSyncClient client;
    private final boolean initialized;

    public ManagedMcpClient(String connectionName, McpConnectionProperties connection, McpSyncClient client, boolean initialized) {
        this.connectionName = connectionName;
        this.connection = connection;
        this.client = client;
        this.initialized = initialized;
    }
}