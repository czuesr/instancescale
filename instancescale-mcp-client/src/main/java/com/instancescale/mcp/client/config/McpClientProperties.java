package com.instancescale.mcp.client.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MCP 客户端全局配置属性，前缀 instancescale.mcp.client。
 *
 * <p>MCP 协议集成的全局配置：控制连接超时、ID 前缀、多连接配置等。</p>
 *
 * <p>配置项说明：</p>
 * <ul>
 *   <li>enabled：是否启用 MCP 客户端 Starter；</li>
 *   <li>type：客户端类型（当前仅支持 SYNC）；</li>
 *   <li>requestTimeoutSeconds：MCP 请求超时时间（默认 60s）；</li>
 *   <li>mcpIdPrefix：MCP Skill ID 前缀（默认 "mcp:"），用于生成全局唯一的 skillId；</li>
 *   <li>connections：多连接配置，key 为连接名称。</li>
 * </ul>
 *
 * <p>MCP ID 构建规则：mcpIdPrefix + ":" + connectionName（如 "mcp:weather-server"）。</p>
 */
@Data
@ConfigurationProperties(prefix = "instancescale.mcp.client")
public class McpClientProperties {

    /**
     * 是否启用 MCP 客户端 Starter
     */
    private boolean enabled = true;

    /**
     * 客户端类型: SYNC / ASYNC（当前仅实现 SYNC）
     */
    private String type = "SYNC";

    /**
     * 请求超时时间（秒）
     */
    private int requestTimeoutSeconds = 60;

    /**
     * MCP Skill ID 前缀
     */
    private String mcpIdPrefix = "mcp:";

    /**
     * 多连接配置，key 为 connection 名
     */
    private Map<String, McpConnectionProperties> connections = new LinkedHashMap<>();

    /**
     * 可选的 Nacos 地址解析。连接写了 nacos-service 且没写 url 时使用。
     */
    private Nacos nacos = new Nacos();

    @Data
    public static class Nacos {
        private boolean enabled = false;
        private String serverAddr = "127.0.0.1:8848";
        private String namespace = "";
        private String group = "DEFAULT_GROUP";
        private String username = "";
        private String password = "";
    }
}