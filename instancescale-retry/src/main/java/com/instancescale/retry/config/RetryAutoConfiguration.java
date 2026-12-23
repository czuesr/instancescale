package com.instancescale.retry.config;

import com.instancescale.retry.aspect.AutoRetryAspect;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.retry.annotation.EnableRetry;

/**
 * 重试模块自动配置：注册 {@link AutoRetryAspect}。
 */
@AutoConfiguration
@EnableRetry
@ConditionalOnProperty(name = "instancescale.retry.enabled", havingValue = "true", matchIfMissing = true)
public class RetryAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public AutoRetryAspect autoRetryAspect() {
        return new AutoRetryAspect();
    }
}
