package com.instancescale.trace;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.restclient.RestClientCustomizer;
import org.springframework.boot.restclient.RestTemplateCustomizer;
import org.springframework.context.annotation.Bean;

/**
 * 链路追踪自动配置：Servlet Filter +（可选）WebFlux WebFilter + RestTemplate 透传。
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = TraceProperties.PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(TraceProperties.class)
public class TraceAutoConfiguration {

    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass(name = "jakarta.servlet.Filter")
    @ConditionalOnMissingBean
    public TraceContextFilter traceContextFilter(TraceProperties properties) {
        return new TraceContextFilter(properties);
    }

    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.REACTIVE)
    @ConditionalOnClass(name = "org.springframework.web.server.WebFilter")
    @ConditionalOnMissingBean
    public TraceWebFilter traceWebFilter(TraceProperties properties) {
        return new TraceWebFilter(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public TraceRestTemplateInterceptor traceRestTemplateInterceptor(TraceProperties properties) {
        return new TraceRestTemplateInterceptor(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public MdcTraceTaskDecorator mdcTraceTaskDecorator() {
        return new MdcTraceTaskDecorator();
    }

    @Bean
    @ConditionalOnClass(RestTemplateCustomizer.class)
    public RestTemplateCustomizer traceRestTemplateCustomizer(TraceRestTemplateInterceptor interceptor) {
        return restTemplate -> restTemplate.getInterceptors().add(interceptor);
    }

    @Bean
    @ConditionalOnClass(RestClientCustomizer.class)
    public RestClientCustomizer traceRestClientCustomizer(TraceRestTemplateInterceptor interceptor) {
        return builder -> builder.requestInterceptor(interceptor);
    }
}
