package com.instancescale.mcp.client.transport;

import com.alibaba.nacos.api.exception.NacosException;
import com.alibaba.nacos.api.naming.NamingFactory;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import com.instancescale.mcp.client.config.McpClientProperties;
import com.instancescale.mcp.client.config.McpConnectionProperties;
import org.springframework.util.StringUtils;

import java.util.Map;
import java.util.Properties;

/**
 * 把 MCP 连接上的 Nacos 服务名解析成 HTTP 地址。优先使用实例 metadata.url。
 */
public class McpNacosUrlResolver implements McpUrlResolver {

    private final McpClientProperties.Nacos nacos;
    private NamingService namingService;

    public McpNacosUrlResolver(McpClientProperties.Nacos nacos) {
        this.nacos = nacos;
    }

    public String resolve(String connectionName, McpConnectionProperties connection) {
        if (nacos == null || !nacos.isEnabled()) {
            throw new IllegalStateException("连接 [" + connectionName + "] 配置了 nacos-service，但 instancescale.mcp.client.nacos.enabled 未打开");
        }
        String service = connection.getNacosService().trim();
        String group = StringUtils.hasText(connection.getNacosGroup())
                ? connection.getNacosGroup().trim()
                : defaultGroup();
        try {
            Instance instance = naming().selectOneHealthyInstance(service, group);
            String url = urlOf(instance);
            if (!StringUtils.hasText(url)) {
                throw new IllegalStateException("Nacos 服务没有可用地址: " + service);
            }
            return url;
        } catch (NacosException ex) {
            throw new IllegalStateException("解析 MCP Nacos 服务失败: " + service + ", " + ex.getMessage(), ex);
        }
    }

    static String urlOf(Instance instance) {
        if (instance == null) {
            return null;
        }
        Map<String, String> metadata = instance.getMetadata();
        if (metadata != null && StringUtils.hasText(metadata.get("url"))) {
            return metadata.get("url").trim();
        }
        if (!StringUtils.hasText(instance.getIp()) || instance.getPort() <= 0) {
            return null;
        }
        return "http://" + instance.getIp() + ":" + instance.getPort();
    }

    private NamingService naming() throws NacosException {
        if (namingService == null) {
            namingService = NamingFactory.createNamingService(clientProperties());
        }
        return namingService;
    }

    private Properties clientProperties() {
        Properties props = new Properties();
        props.setProperty("serverAddr", nacos.getServerAddr());
        if (StringUtils.hasText(nacos.getNamespace())) {
            props.setProperty("namespace", nacos.getNamespace().trim());
        }
        if (StringUtils.hasText(nacos.getUsername())) {
            props.setProperty("username", nacos.getUsername().trim());
        }
        if (StringUtils.hasText(nacos.getPassword())) {
            props.setProperty("password", nacos.getPassword());
        }
        return props;
    }

    private String defaultGroup() {
        return StringUtils.hasText(nacos.getGroup()) ? nacos.getGroup().trim() : "DEFAULT_GROUP";
    }

    @Override
    public void close() {
        if (namingService == null) {
            return;
        }
        try {
            namingService.shutDown();
        } catch (NacosException ignored) {
            // 关闭失败不影响进程退出
        }
        namingService = null;
    }
}
