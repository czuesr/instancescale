package com.instancescale.trace;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.mock.http.client.MockClientHttpRequest;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;

class TraceRestTemplateInterceptorTest {

    private final TraceRestTemplateInterceptor interceptor =
            new TraceRestTemplateInterceptor(new TraceProperties());

    @AfterEach
    void cleanUp() {
        TraceContext.clear();
    }

    @Test
    void propagatesCurrentTraceIdIntoRequestHeader() throws Exception {
        TraceContext.setCurrent("abc123", "span-1");
        MockClientHttpRequest request = new MockClientHttpRequest(HttpMethod.GET, URI.create("http://downstream/api"));

        execute(request);

        assertThat(request.getHeaders().getFirst(TraceContext.DEFAULT_HEADER_NAME)).isEqualTo("abc123");
    }

    @Test
    void doesNotOverrideExistingHeader() throws Exception {
        TraceContext.setCurrent("trace-new", "span");
        MockClientHttpRequest request = new MockClientHttpRequest();
        request.getHeaders().set(TraceContext.DEFAULT_HEADER_NAME, "already-set");

        execute(request);

        assertThat(request.getHeaders().getFirst(TraceContext.DEFAULT_HEADER_NAME)).isEqualTo("already-set");
    }

    @Test
    void doesNothing_whenNoTraceIdInContext() throws Exception {
        MockClientHttpRequest request = new MockClientHttpRequest(HttpMethod.GET, URI.create("http://x"));

        execute(request);

        assertThat(request.getHeaders().getFirst(TraceContext.DEFAULT_HEADER_NAME)).isNull();
    }

    private void execute(MockClientHttpRequest request) throws Exception {
        ClientHttpRequestExecution passthrough = (httpRequest, body) -> null;
        interceptor.intercept(request, new byte[0], passthrough);
    }
}