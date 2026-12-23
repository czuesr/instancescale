package com.instancescale.template.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

/**
 * Feign 客户端配置。
 * <p>
 * 启用 Feign 客户端扫描，自动注册 Feign Client Bean。
 * 框架已提供 FeignEnhanceAutoConfiguration 自动配置重试、熔断、统计等功能。
 * </p>
 */
@Slf4j
@Configuration
@EnableFeignClients(basePackages = {"com.instancescale.template.feign"})
public class FeignConfig {
}
