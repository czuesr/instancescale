package com.instancescale.a2a.client.nacos;

import com.alibaba.nacos.api.exception.NacosException;
import com.alibaba.nacos.api.naming.NamingFactory;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.listener.Event;
import com.alibaba.nacos.api.naming.listener.EventListener;
import com.alibaba.nacos.api.naming.listener.NamingEvent;
import com.alibaba.nacos.api.naming.pojo.Instance;
import com.instancescale.a2a.client.config.GatewayProperties;
import com.instancescale.a2a.client.registry.AgentRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 订阅 Nacos 上的 A2A 服务，把健康实例拉进 {@link AgentRegistry}。
 * 实例下线或心跳丢失后从注册表移除。静态 URL 不受影响。
 */
@Slf4j
@Order(100)
public class GatewayNacosDiscovery implements ApplicationRunner, DisposableBean {

    private final AgentRegistry registry;
    private final GatewayProperties properties;
    private final Map<String, EventListener> listeners = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> discoveredUrls = new ConcurrentHashMap<>();
    private NamingService namingService;

    public GatewayNacosDiscovery(AgentRegistry registry, GatewayProperties properties) {
        this.registry = registry;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        GatewayProperties.Nacos nacos = properties.getNacos();
        List<String> services = services(nacos);
        if (services.isEmpty()) {
            log.warn("已开启 AI Gateway Nacos 发现，但 instancescale.ai.gateway.nacos.services 为空");
            return;
        }
        try {
            namingService = NamingFactory.createNamingService(clientProperties(nacos));
            for (String service : services) {
                subscribe(service, group(nacos));
            }
        } catch (NacosException ex) {
            throw new IllegalStateException("AI Gateway 连接 Nacos 失败: " + ex.getMessage(), ex);
        }
    }

    private void subscribe(String service, String group) throws NacosException {
        sync(service, namingService.selectInstances(service, group, true));
        EventListener listener = event -> onEvent(service, event);
        listeners.put(service, listener);
        namingService.subscribe(service, group, listener);
        log.info("AI Gateway 已订阅 Nacos 服务: {}", service);
    }

    private void onEvent(String service, Event event) {
        if (!(event instanceof NamingEvent namingEvent)) {
            return;
        }
        List<Instance> healthy = new ArrayList<>();
        if (namingEvent.getInstances() != null) {
            for (Instance instance : namingEvent.getInstances()) {
                if (instance != null && instance.isHealthy() && instance.isEnabled()) {
                    healthy.add(instance);
                }
            }
        }
        sync(service, healthy);
    }

    void sync(String service, List<Instance> instances) {
        Set<String> live = new LinkedHashSet<>();
        if (instances != null) {
            for (Instance instance : instances) {
                String url = agentUrl(instance);
                if (!StringUtils.hasText(url)) {
                    continue;
                }
                live.add(url);
                if (registry.containsUrl(url)) {
                    continue;
                }
                try {
                    registry.register(url);
                    log.info("Nacos 发现下游 Agent: service={}, url={}", service, url);
                } catch (RuntimeException ex) {
                    log.warn("拉取 Agent Card 失败，等待下次心跳: url={}, reason={}", url, ex.getMessage());
                }
            }
        }
        Set<String> previous = discoveredUrls.getOrDefault(service, Set.of());
        for (String url : previous) {
            if (!live.contains(url)) {
                registry.unregisterUrl(url);
                log.info("Nacos 下游 Agent 已下线: service={}, url={}", service, url);
            }
        }
        discoveredUrls.put(service, live);
    }

    @Override
    public void destroy() {
        if (namingService == null) {
            return;
        }
        String group = group(properties.getNacos());
        listeners.forEach((service, listener) -> {
            try {
                namingService.unsubscribe(service, group, listener);
            } catch (NacosException ex) {
                log.warn("取消订阅 Nacos 服务失败: service={}, reason={}", service, ex.getMessage());
            }
        });
        listeners.clear();
        try {
            namingService.shutDown();
        } catch (NacosException ex) {
            log.warn("关闭 Gateway Nacos 客户端失败: {}", ex.getMessage());
        }
    }

    static String agentUrl(Instance instance) {
        if (instance == null) {
            return null;
        }
        Map<String, String> metadata = instance.getMetadata();
        if (metadata != null && StringUtils.hasText(metadata.get("url"))) {
            return trimSlash(metadata.get("url"));
        }
        if (!StringUtils.hasText(instance.getIp()) || instance.getPort() <= 0) {
            return null;
        }
        return "http://" + instance.getIp() + ":" + instance.getPort();
    }

    static Properties clientProperties(GatewayProperties.Nacos nacos) {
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

    private static List<String> services(GatewayProperties.Nacos nacos) {
        List<String> services = new ArrayList<>();
        if (nacos == null || nacos.getServices() == null) {
            return services;
        }
        for (String service : nacos.getServices()) {
            if (StringUtils.hasText(service)) {
                services.add(service.trim());
            }
        }
        return services;
    }

    private static String group(GatewayProperties.Nacos nacos) {
        return nacos != null && StringUtils.hasText(nacos.getGroup()) ? nacos.getGroup().trim() : "DEFAULT_GROUP";
    }

    private static String trimSlash(String url) {
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}
