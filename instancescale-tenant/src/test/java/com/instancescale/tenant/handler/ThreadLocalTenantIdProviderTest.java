package com.instancescale.tenant.handler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ThreadLocalTenantIdProviderTest {

    private final ThreadLocalTenantIdProvider provider = new ThreadLocalTenantIdProvider();

    @AfterEach
    void tearDown() {
        provider.clear();
    }

    @Test
    void requiresBoundTenantId() {
        assertThatThrownBy(provider::getTenantId)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Tenant ID is not bound");
    }

    @Test
    void ignoreTenantSkipsAllTables() {
        provider.setTenantId(9L);
        assertThat(provider.ignoreTable("orders")).isFalse();

        provider.setIgnoreTenant(true);
        assertThat(provider.isIgnoreTenant()).isTrue();
        assertThat(provider.ignoreTable("orders")).isTrue();

        provider.setIgnoreTenant(false);
        assertThat(provider.getTenantId()).isEqualTo(9L);
        assertThat(provider.ignoreTable("orders")).isFalse();
    }
}
