package com.instancescale.model.handler;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedJdbcTypes;
import org.apache.ibatis.type.MappedTypes;

import java.sql.CallableStatement;
import java.sql.ParameterMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Date;

/**
 * 将 {@link OffsetDateTime} 按 UTC 读写 {@code timestamp} 和 {@code timestamptz} 列。
 * <p>
 * PostgreSQL {@code timestamp without time zone} 不含时区。若直接绑定 JVM 默认时区的
 * {@link OffsetDateTime}，再经 {@code updateById} 回写，墙钟会被二次偏移。
 * {@code timestamp} 列统一存 UTC 墙钟，读出时补上 {@code Z}。
 * {@code timestamptz} 列按瞬时写入 UTC {@link OffsetDateTime}，读出后再归一到 UTC。
 * </p>
 * <p>
 * 读取时不要调用 {@code getObject(column, LocalDateTime.class)}。PostgreSQL JDBC
 * 不能把 {@code timestamptz} 转成 {@link LocalDateTime}。
 * </p>
 */
@MappedTypes(OffsetDateTime.class)
@MappedJdbcTypes(value = {JdbcType.TIMESTAMP, JdbcType.TIMESTAMP_WITH_TIMEZONE}, includeNullJdbcType = true)
public class UtcOffsetDateTimeTypeHandler extends BaseTypeHandler<OffsetDateTime> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, OffsetDateTime parameter, JdbcType jdbcType)
            throws SQLException {
        OffsetDateTime utc = parameter.withOffsetSameInstant(ZoneOffset.UTC);
        if (storesInstant(ps, i, jdbcType)) {
            ps.setObject(i, utc);
            return;
        }
        ps.setObject(i, utc.toLocalDateTime());
    }

    /**
     * MyBatis 在映射里没写 jdbcType 时会传入 {@code null}。
     * 这时看参数元数据：{@code timestamptz} 必须按瞬时写入，否则会话时区不是 UTC 时会偏 8 小时。
     */
    private static boolean storesInstant(PreparedStatement ps, int index, JdbcType jdbcType) {
        if (jdbcType == JdbcType.TIMESTAMP_WITH_TIMEZONE) {
            return true;
        }
        if (jdbcType == JdbcType.TIMESTAMP) {
            return false;
        }
        try {
            ParameterMetaData metaData = ps.getParameterMetaData();
            return metaData != null && isTimestamptzName(metaData.getParameterTypeName(index));
        } catch (SQLException ignored) {
            return false;
        }
    }

    @Override
    public OffsetDateTime getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return read(rs, rs.findColumn(columnName));
    }

    @Override
    public OffsetDateTime getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return read(rs, columnIndex);
    }

    @Override
    public OffsetDateTime getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        Object raw = cs.getObject(columnIndex);
        if (raw == null || cs.wasNull()) {
            return null;
        }
        if (raw instanceof OffsetDateTime || raw instanceof java.time.ZonedDateTime || raw instanceof java.time.Instant) {
            return toUtc(raw);
        }
        try {
            OffsetDateTime offsetDateTime = cs.getObject(columnIndex, OffsetDateTime.class);
            if (offsetDateTime != null) {
                return offsetDateTime.withOffsetSameInstant(ZoneOffset.UTC);
            }
        } catch (SQLException ignored) {
            // timestamp 列在部分驱动上不能直接取 OffsetDateTime。
        }
        return readTimestampWallClock(raw);
    }

    private static OffsetDateTime read(ResultSet rs, int columnIndex) throws SQLException {
        Object raw = rs.getObject(columnIndex);
        if (raw == null || rs.wasNull()) {
            return null;
        }
        if (raw instanceof OffsetDateTime || isTimestamptz(rs.getMetaData(), columnIndex)) {
            OffsetDateTime offsetDateTime = raw instanceof OffsetDateTime existing
                    ? existing
                    : rs.getObject(columnIndex, OffsetDateTime.class);
            return offsetDateTime == null ? null : offsetDateTime.withOffsetSameInstant(ZoneOffset.UTC);
        }
        return readTimestampWallClock(raw);
    }

    /**
     * {@code timestamp without time zone} 存的是 UTC 墙钟。
     * {@link Timestamp#toInstant()} 会按 JVM 默认时区解释，不能用于这类列。
     */
    private static OffsetDateTime readTimestampWallClock(Object raw) {
        if (raw instanceof LocalDateTime localDateTime) {
            return localDateTime.atOffset(ZoneOffset.UTC);
        }
        if (raw instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime().atOffset(ZoneOffset.UTC);
        }
        return toUtc(raw);
    }

    private static boolean isTimestamptz(ResultSetMetaData metaData, int columnIndex) throws SQLException {
        if (metaData == null) {
            return false;
        }
        return isTimestamptzName(metaData.getColumnTypeName(columnIndex));
    }

    private static boolean isTimestamptzName(String typeName) {
        if (typeName == null) {
            return false;
        }
        String normalized = typeName.toLowerCase();
        return normalized.contains("tz") || normalized.contains("with time zone");
    }

    static OffsetDateTime toUtc(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof OffsetDateTime offsetDateTime) {
            return offsetDateTime.withOffsetSameInstant(ZoneOffset.UTC);
        }
        if (value instanceof ZonedDateTime zonedDateTime) {
            return zonedDateTime.withZoneSameInstant(ZoneOffset.UTC).toOffsetDateTime();
        }
        if (value instanceof Instant instant) {
            return instant.atOffset(ZoneOffset.UTC);
        }
        if (value instanceof LocalDateTime localDateTime) {
            return localDateTime.atOffset(ZoneOffset.UTC);
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant().atOffset(ZoneOffset.UTC);
        }
        if (value instanceof Date date) {
            return date.toInstant().atOffset(ZoneOffset.UTC);
        }
        throw new IllegalArgumentException("Unsupported timestamp type: " + value.getClass().getName());
    }
}
