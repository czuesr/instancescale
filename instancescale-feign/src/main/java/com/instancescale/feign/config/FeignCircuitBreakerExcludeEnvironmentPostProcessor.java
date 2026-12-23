package com.instancescale.feign.config;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.StringUtils;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 排除 Spring Cloud 的 Resilience4j 自动配置。
 * <p>
 * {@code Resilience4JAutoConfiguration} 的 {@code @AutoConfigureAfter} 仍引用 Boot 3 类型，
 * 在 Boot 4 启动时会打出 {@code TypeNotPresentException}。熔断由 instancescale-feign 自己的
 * Resilience4j Registry 处理，因此默认排除该类。用户已显式排除时做合并，不覆盖。
 * </p>
 */
public class FeignCircuitBreakerExcludeEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String EXCLUDE_KEY = "spring.autoconfigure.exclude";
    static final String CLOUD_RESILIENCE4J =
            "org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JAutoConfiguration";
    static final String PROPERTY_SOURCE_NAME = "instancescaleFeignCircuitBreakerExclude";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String existing = environment.getProperty(EXCLUDE_KEY, "");
        Set<String> excludes = new LinkedHashSet<>();
        if (StringUtils.hasText(existing)) {
            for (String item : existing.split(",")) {
                if (StringUtils.hasText(item)) {
                    excludes.add(item.trim());
                }
            }
        }
        if (!excludes.add(CLOUD_RESILIENCE4J)) {
            return;
        }
        environment.getPropertySources().addFirst(new MapPropertySource(
                PROPERTY_SOURCE_NAME, Map.of(EXCLUDE_KEY, String.join(",", excludes))));
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
