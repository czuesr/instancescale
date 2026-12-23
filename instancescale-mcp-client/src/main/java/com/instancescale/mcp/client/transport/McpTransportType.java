package com.instancescale.mcp.client.transport;

/**
 * MCP 传输类型枚举：定义 MCP 协议支持的三种传输方式。
 *
 * <p>MCP（Model Context Protocol）支持多种传输层：</p>
 * <ul>
 *   <li>STDIO：标准输入/输出传输，适用于本地子进程通信；</li>
 *   <li>SSE（Server-Sent Events）：基于 HTTP SSE 的远程传输；</li>
 *   <li>STREAMABLE_HTTP：基于 HTTP 流式传输的远程传输（推荐）。</li>
 * </ul>
 *
 * <p>默认使用 STREAMABLE_HTTP，适用于生产环境的远程 MCP Server 连接。</p>
 */
public enum McpTransportType {

    STDIO,
    SSE,
    STREAMABLE_HTTP
}