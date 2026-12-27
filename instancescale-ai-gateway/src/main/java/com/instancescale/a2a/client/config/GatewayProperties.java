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

    /**
     * 可选的 Nacos 发现。默认关闭，仍可用 {@code agents[].url} 静态注册。
     */
    private Nacos nacos = new Nacos();

    @Data
    public static class AgentConfig {
        private String name;
        private String url;
    }

    @Data
    public static class Nacos {
        /** 是否订阅 Nacos 上的下游 Agent。 */
        private boolean enabled = false;
        private String serverAddr = "127.0.0.1:8848";
        private String namespace = "";
        private String group = "DEFAULT_GROUP";
        /** 要订阅的服务名，通常等于下游 Agent 的 Nacos service-name。 */
        private List<String> services = new ArrayList<>();
        private String username = "";
        private String password = "";
    }
}
