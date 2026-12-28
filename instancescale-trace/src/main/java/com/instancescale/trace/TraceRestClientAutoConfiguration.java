package com.instancescale.trace;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.restclient.RestClientCustomizer;
import org.springframework.boot.restclient.RestTemplateCustomizer;
import org.springframework.context.annotation.Bean;

/**
 * 在 classpath 存在 Boot RestClient 时，把 Trace 透传挂到 RestTemplate / RestClient。
 * 类级别用类型名判断，避免缺少 {@code spring-boot-restclient} 时加载失败。
 */
@AutoConfiguration(after = TraceAutoConfiguration.class)
@ConditionalOnProperty(prefix = TraceProperties.PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnClass(name = {
        "org.springframework.boot.restclient.RestClientCustomizer",
        "org.springframework.boot.restclient.RestTemplateCustomizer"
})
public class TraceRestClientAutoConfiguration {

    @Bean
    @ConditionalOnBean(TraceRestTemplateInterceptor.class)
    public RestTemplateCustomizer traceRestTemplateCustomizer(TraceRestTemplateInterceptor interceptor) {
        return restTemplate -> restTemplate.getInterceptors().add(interceptor);
    }

    @Bean
    @ConditionalOnBean(TraceRestTemplateInterceptor.class)
    public RestClientCustomizer traceRestClientCustomizer(TraceRestTemplateInterceptor interceptor) {
        return builder -> builder.requestInterceptor(interceptor);
    }
}
