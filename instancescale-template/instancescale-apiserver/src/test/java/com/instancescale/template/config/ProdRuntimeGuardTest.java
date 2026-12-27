package com.instancescale.template.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProdRuntimeGuardTest {

    @Test
    void rejectsLocalDefaultPassword() {
        MockEnvironment env = secureProd();
        env.setProperty("spring.datasource.password", "instancescale");
        assertThatThrownBy(() -> new ProdRuntimeGuard(env).run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DB_PASSWORD");
    }

    @Test
    void acceptsReplacedSecrets() {
        assertThatCode(() -> new ProdRuntimeGuard(secureProd()).run(null)).doesNotThrowAnyException();
    }

    private static MockEnvironment secureProd() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        env.setProperty("spring.datasource.password", "db-secret");
        env.setProperty("spring.data.redis.password", "redis-secret");
        env.setProperty("instancescale.file.minio.access-key", "minio-user");
        env.setProperty("instancescale.file.minio.secret-key", "minio-secret");
        env.setProperty("instancescale.template.field-key", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");
        env.setProperty("instancescale.security.gateway-token", "gateway-secret");
        env.setProperty("instancescale.template.demo-login-enabled", "false");
        return env;
    }
}
