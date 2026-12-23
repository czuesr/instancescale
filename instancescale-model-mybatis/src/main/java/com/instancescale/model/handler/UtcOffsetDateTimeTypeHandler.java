package com.instancescale.model.handler;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedJdbcTypes;
import org.apache.ibatis.type.MappedTypes;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * 将 {@link OffsetDateTime} 按 UTC 写入 {@code timestamp} 列。
 * <p>
 * PostgreSQL {@code timestamp without time zone} 不含时区。若直接绑定 JVM 默认时区的
 * {@link OffsetDateTime}，再经 {@code updateById} 回写，墙钟会被二次偏移。
 * 本处理器统一存 UTC 墙钟，读出时补上 {@code Z}。
 * </p>
 */
@MappedTypes(OffsetDateTime.class)
@MappedJdbcTypes(value = {JdbcType.TIMESTAMP, JdbcType.TIMESTAMP_WITH_TIMEZONE}, includeNullJdbcType = true)
public class UtcOffsetDateTimeTypeHandler extends BaseTypeHandler<OffsetDateTime> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, OffsetDateTime parameter, JdbcType jdbcType)
            throws SQLException {
        LocalDateTime utc = parameter.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        ps.setObject(i, utc);
    }

    @Override
    public OffsetDateTime getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return readUtc(rs.getObject(columnName, LocalDateTime.class), rs.getObject(columnName));
    }

    @Override
    public OffsetDateTime getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return readUtc(rs.getObject(columnIndex, LocalDateTime.class), rs.getObject(columnIndex));
    }

    @Override
    public OffsetDateTime getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return readUtc(cs.getObject(columnIndex, LocalDateTime.class), cs.getObject(columnIndex));
    }

    private static OffsetDateTime readUtc(LocalDateTime localDateTime, Object fallback) {
        if (localDateTime != null) {
            return localDateTime.atOffset(ZoneOffset.UTC);
        }
        return toUtc(fallback);
    }

    static OffsetDateTime toUtc(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof OffsetDateTime offsetDateTime) {
            return offsetDateTime.withOffsetSameInstant(ZoneOffset.UTC);
        }
        if (value instanceof LocalDateTime localDateTime) {
            return localDateTime.atOffset(ZoneOffset.UTC);
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant().atOffset(ZoneOffset.UTC);
        }
        throw new IllegalArgumentException("Unsupported timestamp type: " + value.getClass().getName());
    }
}
