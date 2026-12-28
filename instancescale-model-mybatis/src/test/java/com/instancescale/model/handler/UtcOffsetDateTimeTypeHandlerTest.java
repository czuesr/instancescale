package com.instancescale.model.handler;

import org.apache.ibatis.type.JdbcType;
import org.junit.jupiter.api.Test;

import java.sql.ParameterMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UtcOffsetDateTimeTypeHandlerTest {

    private final UtcOffsetDateTimeTypeHandler handler = new UtcOffsetDateTimeTypeHandler();

    @Test
    void readsLocalDateTimeAsUtc() {
        OffsetDateTime value = UtcOffsetDateTimeTypeHandler.toUtc(LocalDateTime.of(2026, 12, 22, 4, 48, 0));
        assertThat(value).isEqualTo(OffsetDateTime.of(2026, 12, 22, 4, 48, 0, 0, ZoneOffset.UTC));
    }

    @Test
    void readsTimestampInstantAsUtc() {
        Instant instant = Instant.parse("2026-12-22T04:48:00Z");
        OffsetDateTime value = UtcOffsetDateTimeTypeHandler.toUtc(Timestamp.from(instant));
        assertThat(value.toInstant()).isEqualTo(instant);
    }

    @Test
    void readsOffsetDateTimeAsUtc() {
        OffsetDateTime value = UtcOffsetDateTimeTypeHandler.toUtc(
                OffsetDateTime.of(2026, 12, 22, 12, 48, 0, 0, ZoneOffset.ofHours(8)));
        assertThat(value).isEqualTo(OffsetDateTime.of(2026, 12, 22, 4, 48, 0, 0, ZoneOffset.UTC));
    }

    @Test
    void readsTimestamptzWithoutForcingLocalDateTime() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        OffsetDateTime stored = OffsetDateTime.of(2026, 12, 22, 12, 48, 0, 0, ZoneOffset.ofHours(8));
        when(rs.findColumn("created_at")).thenReturn(1);
        when(rs.getObject(1)).thenReturn(stored);
        when(rs.getObject("created_at", LocalDateTime.class))
                .thenThrow(new java.sql.SQLException("Cannot convert TIMESTAMPTZ to LocalDateTime"));

        OffsetDateTime value = handler.getNullableResult(rs, "created_at");

        assertThat(value).isEqualTo(OffsetDateTime.of(2026, 12, 22, 4, 48, 0, 0, ZoneOffset.UTC));
    }

    @Test
    void writesTimestampAsUtcLocalDateTime() throws Exception {
        PreparedStatement ps = mock(PreparedStatement.class);
        OffsetDateTime value = OffsetDateTime.of(2026, 12, 22, 12, 48, 0, 0, ZoneOffset.ofHours(8));

        handler.setNonNullParameter(ps, 1, value, JdbcType.TIMESTAMP);

        verify(ps).setObject(1, LocalDateTime.of(2026, 12, 22, 4, 48, 0));
    }

    @Test
    void writesTimestamptzAsUtcOffsetDateTime() throws Exception {
        PreparedStatement ps = mock(PreparedStatement.class);
        OffsetDateTime value = OffsetDateTime.of(2026, 12, 22, 12, 48, 0, 0, ZoneOffset.ofHours(8));

        handler.setNonNullParameter(ps, 1, value, JdbcType.TIMESTAMP_WITH_TIMEZONE);

        verify(ps).setObject(1, OffsetDateTime.of(2026, 12, 22, 4, 48, 0, 0, ZoneOffset.UTC));
    }

    @Test
    void writesTimestamptzFromParameterMetadataWhenJdbcTypeMissing() throws Exception {
        PreparedStatement ps = mock(PreparedStatement.class);
        ParameterMetaData metaData = mock(ParameterMetaData.class);
        when(ps.getParameterMetaData()).thenReturn(metaData);
        when(metaData.getParameterTypeName(1)).thenReturn("timestamptz");
        OffsetDateTime value = OffsetDateTime.of(2026, 12, 22, 12, 48, 0, 0, ZoneOffset.ofHours(8));

        handler.setNonNullParameter(ps, 1, value, null);

        verify(ps).setObject(1, OffsetDateTime.of(2026, 12, 22, 4, 48, 0, 0, ZoneOffset.UTC));
    }
}
