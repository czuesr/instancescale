package com.instancescale.mcp.client.transport;

import com.instancescale.mcp.client.config.McpClientProperties;
import com.instancescale.mcp.client.config.McpConnectionProperties;
import io.modelcontextprotocol.client.McpSyncClient;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * MCP 连接生命周期管理器：管理所有 MCP 连接的创建、初始化和销毁。
 *
 * <p>MCP 协议集成的核心管理器：</p>
 * <ul>
 *   <li>初始化：遍历 McpClientProperties.connections，为每个启用的连接创建 McpSyncClient；</li>
 *   <li>查询：按 connectionName 获取 ManagedMcpClient 实例；</li>
 *   <li>销毁：应用关闭时优雅关闭所有连接（@PreDestroy）。</li>
 * </ul>
 *
 * <p>MCP ID 构建规则：通过 buildId() 方法为每个连接生成唯一的 MCP Skill ID，
 * 格式为 "{prefix}:{connectionName}"（如 "mcp:weather-server"）。</p>
 *
 * <p>数据流向：McpClientManager → McpRegistrar → McpToolRegistry → SkillProviderRegistry</p>
 */
@Slf4j
public class McpClientManager {

    private final McpClientProperties clientProperties;
    private final McpClientFactory clientFactory;
    private final Map<String, ManagedMcpClient> clients = new LinkedHashMap<>();
    private McpUrlResolver nacosUrlResolver;

    public McpClientManager(McpClientProperties clientProperties) {
        this.clientProperties = clientProperties;
        this.clientFactory = new McpClientFactory(clientProperties);
    }

    public void initialize() {
        Map<String, McpConnectionProperties> connections = clientProperties.getConnections();
        if (connections.isEmpty()) {
            log.info("[McpClientManager] 未配置 MCP 连接，跳过初始化");
            return;
        }
        connections.forEach(this::initializeConnection);
        log.info("[McpClientManager] MCP 连接初始化完成: total={}, success={}", connections.size(), clients.size());
    }

    private void initializeConnection(String connectionName, McpConnectionProperties connection) {
        if (Boolean.FALSE.equals(connection.getEnabled())) {
            log.info("[McpClientManager] 连接 [{}] 已禁用，跳过", connectionName);
            return;
        }
        try {
            resolveNacosUrl(connectionName, connection);
            McpSyncClient client = clientFactory.create(connectionName, connection);
            client.initialize();
            clients.put(connectionName, new ManagedMcpClient(connectionName, connection, client, true));
            log.info("[McpClientManager] 连接 [{}] 初始化成功, transport={}", connectionName, connection.getTransport());
        } catch (Exception ex) {
            log.error("[McpClientManager] 连接 [{}] 初始化失败: {}", connectionName, ex.getMessage(), ex);
        }
    }

    public Map<String, ManagedMcpClient> getClients() {
        return Collections.unmodifiableMap(clients);
    }

    public Optional<ManagedMcpClient> getClient(String connectionName) {
        return Optional.ofNullable(clients.get(connectionName));
    }

    @PreDestroy
    public void destroy() {
        clients.forEach((name, managed) -> closeClient(name, managed.getClient()));
        clients.clear();
        if (nacosUrlResolver != null) {
            nacosUrlResolver.close();
            nacosUrlResolver = null;
        }
    }

    private void resolveNacosUrl(String connectionName, McpConnectionProperties connection) {
        if (connection.getTransport() == McpTransportType.STDIO || StringUtils.hasText(connection.getUrl())) {
            return;
        }
        if (!StringUtils.hasText(connection.getNacosService())) {
            return;
        }
        if (!nacosPresent()) {
            throw new IllegalStateException("连接 [" + connectionName + "] 使用 nacos-service 需要依赖 com.alibaba.nacos:nacos-client");
        }
        if (nacosUrlResolver == null) {
            nacosUrlResolver = createNacosResolver();
        }
        String url = nacosUrlResolver.resolve(connectionName, connection);
        connection.setUrl(url);
        log.info("[McpClientManager] 连接 [{}] 通过 Nacos 解析到 {}", connectionName, url);
    }

    private McpUrlResolver createNacosResolver() {
        try {
            Class<?> type = Class.forName("com.instancescale.mcp.client.transport.McpNacosUrlResolver");
            return (McpUrlResolver) type.getConstructor(com.instancescale.mcp.client.config.McpClientProperties.Nacos.class)
                    .newInstance(clientProperties.getNacos());
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("无法创建 MCP Nacos 地址解析器", ex);
        }
    }

    private static boolean nacosPresent() {
        try {
            Class.forName("com.alibaba.nacos.api.naming.NamingService");
            Class.forName("com.instancescale.mcp.client.transport.McpNacosUrlResolver");
            return true;
        } catch (ClassNotFoundException ex) {
            return false;
        }
    }

    private void closeClient(String connectionName, McpSyncClient client) {
        try {
            client.closeGracefully();
            log.info("[McpClientManager] 连接 [{}] 已关闭", connectionName);
        } catch (Exception ex) {
            log.warn("[McpClientManager] 连接 [{}] 关闭异常: {}", connectionName, ex.getMessage());
        }
    }

    public String buildId(String connectionName) {
        String prefix = clientProperties.getMcpIdPrefix();
        if (!StringUtils.hasText(prefix)) {
            return connectionName;
        }
        if (prefix.endsWith(":")) {
            return prefix + connectionName;
        }
        return prefix + ":" + connectionName;
    }
}