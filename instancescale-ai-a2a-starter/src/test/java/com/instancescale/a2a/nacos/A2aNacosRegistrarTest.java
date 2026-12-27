package com.instancescale.a2a.nacos;

import com.alibaba.nacos.api.naming.pojo.Instance;
import com.instancescale.a2a.config.A2aProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class A2aNacosRegistrarTest {

    @Test
    void localhostUrlRegistersLoopbackAndKeepsCardUrl() {
        A2aProperties properties = new A2aProperties();
        properties.setName("echo-agent");
        properties.setUrl("http://localhost:8081/");

        Instance instance = A2aNacosRegistrar.buildInstance(properties);

        assertThat(instance.getIp()).isEqualTo("127.0.0.1");
        assertThat(instance.getPort()).isEqualTo(8081);
        assertThat(instance.isEphemeral()).isTrue();
        assertThat(instance.getMetadata())
                .containsEntry("protocol", "a2a")
                .containsEntry("url", "http://localhost:8081")
                .containsEntry("agentName", "echo-agent");
    }
}
