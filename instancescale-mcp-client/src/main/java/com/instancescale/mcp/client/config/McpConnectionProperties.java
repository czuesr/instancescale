package com.instancescale.mcp.client.config;

import com.instancescale.mcp.client.transport.McpTransportType;
import lombok.Data;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 单个 MCP 连接配置属性。
 *
 * <p>MCP 协议的连接参数：支持三种传输类型（STDIO/SSE/STREAMABLE_HTTP），
 * 每种类型有不同的配置项。</p>
 *
 * <p>配置项说明：</p>
 * <ul>
 *   <li>enabled：是否启用此连接；</li>
 *   <li>name/description：Skill 元信息，供路由阶段使用；</li>
 *   <li>transport：传输类型，默认 STREAMABLE_HTTP；</li>
 *   <li>command/args/env：STDIO 模式的子进程配置；</li>
 *   <li>url/endpoint/sseEndpoint：SSE/STREAMABLE_HTTP 模式的远程地址配置；</li>
 *   <li>headers：HTTP 请求头（如鉴权 token）。</li>
 * </ul>
 *
 * <p>配置示例：</p>
 * <pre>
 * instancescale.mcp.client.connections:
 *   weather-server:
 *     name: 天气服务
 *     transport: STREAMABLE_HTTP
 *     url: http://localhost:3000
 *     endpoint: /mcp/stream
 * </pre>
 */
@Data
public class McpConnectionProperties {

    /**
     * 是否启用
     */
    private Boolean enabled = true;

    /**
     * 连接名称
     */
    private String name;

    /**
     * Skill 描述，供上层 SkillRouter 使用
     */
    private String description;

    /**
     * 传输类型
     */
    private McpTransportType transport = McpTransportType.STREAMABLE_HTTP;

    /**
     * stdio: 启动命令
     */
    private String command;

    /**
     * stdio: 命令参数
     */
    private List<String> args = new ArrayList<>();

    /**
     * stdio: 环境变量
     */
    private Map<String, String> env = new HashMap<>();

    /**
     * sse / streamable-http: 服务地址，支持带 path 的完整 URL
     */
    private String url;

    /**
     * HTTP 连接未写 url 时，用这个 Nacos 服务名解析一台健康实例。
     */
    private String nacosService;

    /**
     * 解析 nacos-service 时的分组。空则使用 instancescale.mcp.client.nacos.group。
     */
    private String nacosGroup;

    /**
     * streamable-http: endpoint 路径，默认 /mcp/stream
     */
    private String endpoint = "/mcp/stream";

    /**
     * sse: SSE 路径，默认 /sse
     */
    private String sseEndpoint = "/sse";

    /**
     * HTTP 请求头（如 app-token）
     */
    private Map<String, String> headers = new HashMap<>();
}