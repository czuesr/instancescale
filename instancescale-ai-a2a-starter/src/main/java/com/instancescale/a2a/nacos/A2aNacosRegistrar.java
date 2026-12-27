package com.instancescale.a2a.nacos;

import com.alibaba.nacos.api.exception.NacosException;
import com.alibaba.nacos.api.naming.NamingFactory;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import com.instancescale.a2a.config.A2aProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * 应用就绪后把 A2A Agent 注册为 Nacos 临时实例。
 * 心跳由 nacos-client 维持；进程退出时主动注销。
 */
@Slf4j
public class A2aNacosRegistrar implements ApplicationListener<ApplicationReadyEvent>, DisposableBean {

    private final A2aProperties properties;
    private NamingService namingService;
    private Instance registered;

    public A2aNacosRegistrar(A2aProperties properties) {
        this.properties = properties;
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        A2aProperties.Nacos nacos = properties.getNacos();
        String serviceName = serviceName(nacos);
        if (!StringUtils.hasText(serviceName)) {
            throw new IllegalStateException("开启 A2A Nacos 注册时必须配置 instancescale.ai.a2a.name 或 nacos.service-name");
        }
        try {
            namingService = NamingFactory.createNamingService(clientProperties(nacos));
            registered = buildInstance(nacos);
            namingService.registerInstance(serviceName, group(nacos), registered);
            log.info("A2A Agent 已注册到 Nacos: service={}, ip={}, port={}, url={}",
                    serviceName, registered.getIp(), registered.getPort(), properties.getUrl());
        } catch (NacosException ex) {
            throw new IllegalStateException("A2A Agent 注册 Nacos 失败: " + ex.getMessage(), ex);
        }
    }

    @Override
    public void destroy() {
        if (namingService == null) {
            return;
        }
        A2aProperties.Nacos nacos = properties.getNacos();
        try {
            if (registered != null) {
                namingService.deregisterInstance(serviceName(nacos), group(nacos), registered);
            }
        } catch (NacosException ex) {
            log.warn("A2A Agent 注销 Nacos 失败: {}", ex.getMessage());
        } finally {
            try {
                namingService.shutDown();
            } catch (NacosException ex) {
                log.warn("关闭 A2A Nacos 客户端失败: {}", ex.getMessage());
            }
        }
    }

    static Instance buildInstance(A2aProperties properties) {
        return buildInstance(properties, properties.getNacos());
    }

    private Instance buildInstance(A2aProperties.Nacos nacos) {
        return buildInstance(properties, nacos);
    }

    private static Instance buildInstance(A2aProperties properties, A2aProperties.Nacos nacos) {
        String advertisedUrl = trimSlash(properties.getUrl());
        URI uri = URI.create(advertisedUrl);
        String ip = StringUtils.hasText(nacos.getIp()) ? nacos.getIp().trim() : advertiseIp(uri.getHost());
        int port = nacos.getPort() > 0 ? nacos.getPort() : advertisePort(uri);
        Instance instance = new Instance();
        instance.setIp(ip);
        instance.setPort(port);
        instance.setEphemeral(true);
        instance.setHealthy(true);
        instance.setEnabled(true);
        Map<String, String> metadata = new HashMap<>();
        metadata.put("protocol", "a2a");
        metadata.put("url", advertisedUrl);
        if (StringUtils.hasText(properties.getName())) {
            metadata.put("agentName", properties.getName());
        }
        instance.setMetadata(metadata);
        return instance;
    }

    static Properties clientProperties(A2aProperties.Nacos nacos) {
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

    private String serviceName(A2aProperties.Nacos nacos) {
        if (nacos != null && StringUtils.hasText(nacos.getServiceName())) {
            return nacos.getServiceName().trim();
        }
        return properties.getName();
    }

    private static String group(A2aProperties.Nacos nacos) {
        return nacos != null && StringUtils.hasText(nacos.getGroup()) ? nacos.getGroup().trim() : "DEFAULT_GROUP";
    }

    private static String advertiseIp(String host) {
        if (!StringUtils.hasText(host) || "localhost".equalsIgnoreCase(host) || "0.0.0.0".equals(host)) {
            return "127.0.0.1";
        }
        return host;
    }

    private static int advertisePort(URI uri) {
        if (uri.getPort() > 0) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private static String trimSlash(String url) {
        if (!StringUtils.hasText(url)) {
            throw new IllegalStateException("开启 A2A Nacos 注册时必须配置 instancescale.ai.a2a.url");
        }
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}
