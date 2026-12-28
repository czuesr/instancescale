package com.instancescale.model.handler;

import org.apache.ibatis.type.JdbcType;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 需要本机 PostgreSQL。CI 的框架单测阶段不会启动数据库，连不上时跳过。
 */
class UtcOffsetDateTimePostgresTest {

    private final UtcOffsetDateTimeTypeHandler handler = new UtcOffsetDateTimeTypeHandler();

    @Test
    void readsAndWritesTimestampAndTimestamptz() throws Exception {
        try (Connection connection = open()) {
            Assumptions.assumeTrue(connection != null, "PostgreSQL is not available");
            try (Statement statement = connection.createStatement()) {
                statement.execute("SET TIME ZONE 'Asia/Shanghai'");
                statement.execute("CREATE TEMP TABLE ts_plain (id int primary key, ts timestamp)");
                statement.execute("CREATE TEMP TABLE ts_tz (id int primary key, ts timestamptz)");
            }

            OffsetDateTime input = OffsetDateTime.of(2026, 12, 22, 12, 48, 0, 0, ZoneOffset.ofHours(8));
            OffsetDateTime expected = OffsetDateTime.of(2026, 12, 22, 4, 48, 0, 0, ZoneOffset.UTC);

            insert(connection, "ts_plain", input, null);
            insert(connection, "ts_tz", input, null);

            assertThat(read(connection, "ts_plain")).isEqualTo(expected);
            assertThat(read(connection, "ts_tz")).isEqualTo(expected);
            assertThat(timestampWallClock(connection, "ts_plain")).isEqualTo("2026-12-22 04:48:00");
            assertThat(timestamptzUtcWallClock(connection)).isEqualTo("2026-12-22 04:48:00");

            try (PreparedStatement ps = connection.prepareStatement("SELECT ts FROM ts_tz WHERE id = 1");
                 ResultSet rs = ps.executeQuery()) {
                assertThat(rs.next()).isTrue();
                assertThatThrownBy(() -> rs.getObject("ts", LocalDateTime.class))
                        .isInstanceOf(SQLException.class)
                        .hasMessageContaining("TIMESTAMPTZ")
                        .hasMessageContaining("LocalDateTime");
            }
        }
    }

    private void insert(Connection connection, String table, OffsetDateTime value, JdbcType jdbcType)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("INSERT INTO " + table + " (id, ts) VALUES (1, ?)")) {
            handler.setNonNullParameter(ps, 1, value, jdbcType);
            ps.executeUpdate();
        }
    }

    private String timestampWallClock(Connection connection, String table) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT ts::text FROM " + table + " WHERE id = 1");
             ResultSet rs = ps.executeQuery()) {
            assertThat(rs.next()).isTrue();
            return rs.getString(1);
        }
    }

    private String timestamptzUtcWallClock(Connection connection) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT (ts AT TIME ZONE 'UTC')::text FROM ts_tz WHERE id = 1");
             ResultSet rs = ps.executeQuery()) {
            assertThat(rs.next()).isTrue();
            return rs.getString(1);
        }
    }

    private OffsetDateTime read(Connection connection, String table) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT ts FROM " + table + " WHERE id = 1");
             ResultSet rs = ps.executeQuery()) {
            assertThat(rs.next()).isTrue();
            return handler.getNullableResult(rs, "ts");
        }
    }

    private static Connection open() {
        String url = env("INSTANCESCALE_TEST_JDBC_URL", "jdbc:postgresql://127.0.0.1:5432/instancescale_user");
        String user = env("INSTANCESCALE_TEST_JDBC_USER", "postgres");
        String password = env("INSTANCESCALE_TEST_JDBC_PASSWORD", "instancescale");
        try {
            return DriverManager.getConnection(url, user, password);
        } catch (SQLException ex) {
            return null;
        }
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
