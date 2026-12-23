package com.instancescale.trace;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class TraceContextFilterTest {

    @AfterEach
    void cleanUp() {
        TraceContext.clear();
    }

    @Test
    void generatesTraceId_whenNoInboundHeader() throws Exception {
        TraceProperties properties = new TraceProperties();
        TraceContextFilter filter = new TraceContextFilter(properties);
        MockHttpServletRequest request = request("/v1/chat");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> traceAtChain = new AtomicReference<>();

        filter.doFilter(request, response, chainCapturingTraceId(traceAtChain));

        assertThat(response.getHeader(properties.getHeaderName())).isNotBlank();
        assertThat(traceAtChain.get()).isNotBlank();
    }

    @Test
    void inheritsInboundHeader_whenConfigured() throws Exception {
        TraceProperties properties = new TraceProperties();
        TraceContextFilter filter = new TraceContextFilter(properties);
        MockHttpServletRequest request = request("/v1/chat");
        request.addHeader(properties.getHeaderName(), "upstream-trace");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> traceAtChain = new AtomicReference<>();

        filter.doFilter(request, response, chainCapturingTraceId(traceAtChain));

        assertThat(response.getHeader(properties.getHeaderName())).isEqualTo("upstream-trace");
        assertThat(traceAtChain.get()).isEqualTo("upstream-trace");
    }

    @Test
    void regeneratesTraceId_whenInboundHeaderIsUnsafe() throws Exception {
        TraceProperties properties = new TraceProperties();
        TraceContextFilter filter = new TraceContextFilter(properties);
        MockHttpServletRequest request = request("/v1/chat");
        request.addHeader(properties.getHeaderName(), "bad trace id");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> traceAtChain = new AtomicReference<>();

        filter.doFilter(request, response, chainCapturingTraceId(traceAtChain));

        assertThat(traceAtChain.get()).isNotBlank().isNotEqualTo("bad trace id");
        assertThat(TraceContext.isAcceptable(traceAtChain.get())).isTrue();
    }

    @Test
    void regeneratesTraceId_whenInheritDisabled() throws Exception {
        TraceProperties properties = new TraceProperties();
        properties.setInherit(false);
        TraceContextFilter filter = new TraceContextFilter(properties);
        MockHttpServletRequest request = request("/v1/chat");
        request.addHeader(properties.getHeaderName(), "upstream-trace");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> traceAtChain = new AtomicReference<>();

        filter.doFilter(request, response, chainCapturingTraceId(traceAtChain));

        assertThat(traceAtChain.get()).isNotBlank().isNotEqualTo("upstream-trace");
    }

    @Test
    void skipsExcludedPaths() throws Exception {
        TraceProperties properties = new TraceProperties();
        TraceContextFilter filter = new TraceContextFilter(properties);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> traceAtChain = new AtomicReference<>();

        filter.doFilter(request("/actuator/health"), response, chainCapturingTraceId(traceAtChain));

        assertThat(response.getHeader(properties.getHeaderName())).isNull();
        assertThat(traceAtChain.get()).isNull();
    }

    @Test
    void cleansUpMdcAfterRequest() throws Exception {
        TraceContextFilter filter = new TraceContextFilter(new TraceProperties());
        MockHttpServletRequest request = request("/v1/chat");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chainCapturingTraceId(new AtomicReference<>()));

        assertThat(TraceContext.currentTraceId()).isNull();
        assertThat(TraceContext.currentSpanId()).isNull();
    }

    private FilterChain chainCapturingTraceId(AtomicReference<String> target) {
        return (req, res) -> target.set(TraceContext.currentTraceId());
    }

    private MockHttpServletRequest request(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest(new MockServletContext());
        request.setRequestURI(uri);
        return request;
    }
}