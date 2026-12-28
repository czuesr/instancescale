package com.instancescale.trace;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * 链路追踪自动配置：Servlet Filter +（可选）WebFlux WebFilter。
 * RestTemplate / RestClient 透传见 {@link TraceRestClientAutoConfiguration}，
 * 避免在没有 {@code spring-boot-restclient} 时加载 Boot 4 的 RestClient 类型。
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
}
