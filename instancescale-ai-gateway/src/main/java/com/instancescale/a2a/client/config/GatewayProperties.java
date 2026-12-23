package com.instancescale.a2a.client.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * AI Gateway 配置属性，前缀 instancescale.ai.gateway。
 *
 * <p>管理下游 Agent 的连接配置：每个 Agent 包含 name 和 url 两个字段。</p>
 *
 * <p>配置示例：</p>
 * <pre>
 * instancescale.ai.gateway.agents:
 *   - name: weather-agent
 *     url: http://localhost:8081
 *   - name: report-agent
 *     url: http://localhost:8082
 * </pre>
 *
 * <p>启动时 AgentRegistrar 只使用 url 去拉取 Agent Card。
 * 注册表的 key 是 Card 里的 name，不是这里的 name；name 目前只作备注。url 不要带末尾斜杠。</p>
 */
@Data
@ConfigurationProperties(prefix = "instancescale.ai.gateway")
public class GatewayProperties {

    private List<AgentConfig> agents = new ArrayList<>();

    /** RestTemplate 连接超时（毫秒） */
    private int connectTimeoutMs = 5000;

    /** RestTemplate 读超时（毫秒） */
    private int readTimeoutMs = 60_000;

    @Data
    public static class AgentConfig {
        private String name;
        private String url;
    }
}
