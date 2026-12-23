package com.instancescale.common.config;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UtcJdbcAutoConfigurationTest {

    @Test
    void postgresUrlGetsUtcSessionSql() {
        assertThat(UtcJdbcAutoConfiguration.utcInitSql(
                "jdbc:postgresql://localhost:5432/instancescale_user"))
                .isEqualTo("SET TIME ZONE 'UTC'");
    }

    @Test
    void mysqlUrlGetsUtcSessionSql() {
        assertThat(UtcJdbcAutoConfiguration.utcInitSql("jdbc:mysql://localhost:3306/demo"))
                .isEqualTo("SET time_zone = '+00:00'");
    }

    @Test
    void appliesInitSqlWhenMissing() {
        HikariDataSource hikari = new HikariDataSource();
        hikari.setJdbcUrl("jdbc:postgresql://localhost:5432/instancescale_user");
        UtcJdbcAutoConfiguration.applyUtcSession(hikari);
        assertThat(hikari.getConnectionInitSql()).isEqualTo("SET TIME ZONE 'UTC'");
        hikari.close();
    }
}
