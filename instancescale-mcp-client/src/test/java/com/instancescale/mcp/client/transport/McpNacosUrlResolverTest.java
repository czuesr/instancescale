package com.instancescale.mcp.client.transport;

import com.alibaba.nacos.api.naming.pojo.Instance;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class McpNacosUrlResolverTest {

    @Test
    void metadataUrlWinsOverIpAndPort() {
        Instance instance = new Instance();
        instance.setIp("10.0.0.8");
        instance.setPort(3000);
        instance.setMetadata(Map.of("url", "http://mcp.internal:3000"));

        assertThat(McpNacosUrlResolver.urlOf(instance)).isEqualTo("http://mcp.internal:3000");
    }

    @Test
    void fallsBackToHttpIpPort() {
        Instance instance = new Instance();
        instance.setIp("127.0.0.1");
        instance.setPort(3000);

        assertThat(McpNacosUrlResolver.urlOf(instance)).isEqualTo("http://127.0.0.1:3000");
    }
}
