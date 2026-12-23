package com.instancescale.mcp.client.core;

/**
 * MCP Skill 来源枚举：区分 MCP 连接是本地进程还是远程服务。
 *
 * <ul>
 *   <li>LOCAL：本地子进程 MCP Server（STDIO 传输）；</li>
 *   <li>EXTERNAL：远程 MCP Server（SSE/STREAMABLE_HTTP 传输）。</li>
 * </ul>
 */
public enum McpSource {
    /** 本地 MCP Server（STDIO 传输） */
    LOCAL,
    /** 远程 MCP Server（SSE/STREAMABLE_HTTP 传输） */
    EXTERNAL
}