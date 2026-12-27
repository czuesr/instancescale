package com.instancescale.mcp.client.transport;

import com.instancescale.mcp.client.config.McpConnectionProperties;

/**
 * 把未写死的 MCP 地址解析成可连接 URL。实现类可以依赖 Nacos，管理器本身不直接引用。
 */
public interface McpUrlResolver extends AutoCloseable {

    String resolve(String connectionName, McpConnectionProperties connection);

    @Override
    void close();
}
