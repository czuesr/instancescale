package com.instancescale.model.handler;

import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class UtcOffsetDateTimeTypeHandlerTest {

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
}
