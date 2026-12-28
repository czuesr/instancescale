package com.instancescale.trace;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.restclient.RestClientCustomizer;
import org.springframework.boot.restclient.RestTemplateCustomizer;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;

class TraceAutoConfigurationStartupTest {

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withUserConfiguration(TraceTestApplication.class);

    @Test
    void startsServletTraceWithoutRestClient() {
        runner.withClassLoader(new FilteredClassLoader(
                        RestClientCustomizer.class, RestTemplateCustomizer.class))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(TraceContextFilter.class);
                    TraceContextFilter filter = context.getBean(TraceContextFilter.class);
                    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/orders");
                    MockHttpServletResponse response = new MockHttpServletResponse();
                    filter.doFilter(request, response, (req, res) -> {
                    });
                    assertThat(response.getHeader(context.getBean(TraceProperties.class).getHeaderName())).isNotBlank();
                    assertThat(context).doesNotHaveBean("traceRestTemplateCustomizer");
                    assertThat(context).doesNotHaveBean("traceRestClientCustomizer");
                });
    }

    @Test
    void registersRestClientCustomizersWhenRestClientPresent() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(TraceContextFilter.class);
            assertThat(context).hasBean("traceRestTemplateCustomizer");
            assertThat(context).hasBean("traceRestClientCustomizer");

            RestTemplate restTemplate = new RestTemplate();
            context.getBean("traceRestTemplateCustomizer", RestTemplateCustomizer.class).customize(restTemplate);
            assertThat(restTemplate.getInterceptors())
                    .anyMatch(TraceRestTemplateInterceptor.class::isInstance);

            RestClient.Builder builder = RestClient.builder();
            context.getBean("traceRestClientCustomizer", RestClientCustomizer.class).customize(builder);
            assertThat(builder).isNotNull();
        });
    }

    @Configuration
    @EnableAutoConfiguration
    static class TraceTestApplication {
    }
}
