package com.instancescale.feign.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

class FeignCircuitBreakerExcludeEnvironmentPostProcessorTest {

    @Test
    void addsCloudResilienceExclude() {
        MockEnvironment environment = new MockEnvironment();
        new FeignCircuitBreakerExcludeEnvironmentPostProcessor()
                .postProcessEnvironment(environment, new SpringApplication());
        assertThat(environment.getProperty("spring.autoconfigure.exclude"))
                .contains(FeignCircuitBreakerExcludeEnvironmentPostProcessor.CLOUD_RESILIENCE4J);
    }

    @Test
    void mergesExistingExclude() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("spring.autoconfigure.exclude", "com.example.Foo");
        new FeignCircuitBreakerExcludeEnvironmentPostProcessor()
                .postProcessEnvironment(environment, new SpringApplication());
        String exclude = environment.getProperty("spring.autoconfigure.exclude");
        assertThat(exclude).contains("com.example.Foo");
        assertThat(exclude).contains(FeignCircuitBreakerExcludeEnvironmentPostProcessor.CLOUD_RESILIENCE4J);
    }
}
