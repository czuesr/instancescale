package com.instancescale.trace;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TraceContextTest {

    @AfterEach
    void cleanUp() {
        TraceContext.clear();
    }

    @Test
    void generateId_returns16HexChars() {
        String id = TraceContext.generateId();
        assertThat(id).hasSize(16).matches("[0-9a-f]{16}");
    }

    @Test
    void setCurrentAndReadBack() {
        TraceContext.setCurrent("trace-1", "span-1");
        assertThat(TraceContext.currentTraceId()).isEqualTo("trace-1");
        assertThat(TraceContext.currentSpanId()).isEqualTo("span-1");
    }

    @Test
    void clear_removesBothKeys() {
        TraceContext.setCurrent("t", "s");
        TraceContext.clear();
        assertThat(TraceContext.currentTraceId()).isNull();
        assertThat(TraceContext.currentSpanId()).isNull();
    }

    @Test
    void copyAndRestore_preservesFullContext() {
        TraceContext.setCurrent("t", "s");
        org.slf4j.MDC.put("requestId", "r1");

        Map<String, String> copy = TraceContext.copyContextMap();
        assertThat(copy).containsKeys(TraceContext.TRACE_KEY, TraceContext.SPAN_KEY, "requestId");

        TraceContext.setCurrent("other", "other");
        TraceContext.restore(copy);
        assertThat(TraceContext.currentTraceId()).isEqualTo("t");
        assertThat(org.slf4j.MDC.get("requestId")).isEqualTo("r1");
    }
}