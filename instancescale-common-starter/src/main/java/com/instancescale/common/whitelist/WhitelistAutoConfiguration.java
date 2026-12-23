package com.instancescale.common.whitelist;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 白名单功能自动配置类。
 * <p>
 * 负责在 Spring Boot 应用启动时，根据配置项自动装配白名单相关的组件。
 * 当 {@code instancescale.whitelist.report.enabled=true} 时，将自动创建
 * API 路径扫描器和 Redis 上报器，实现白名单路径的自动发现与上报。
 * </p>
 *
 * <h3>前提条件</h3>
 * <ul>
 *   <li>应用必须是 Servlet 类型的 Web 应用</li>
 *   <li>需要配置 {@code instancescale.whitelist.report.enabled=true} 才会启用上报功能</li>
 * </ul>
 *
 * <h3>启用的配置属性类</h3>
 * <ul>
 *   <li>{@link WhitelistReportProperties} - 白名单上报相关配置</li>
 *   <li>{@link WhitelistRedisProperties} - 白名单 Redis 读取相关配置</li>
 * </ul>
 *
 * @author InstanceScale
 * @see PublicApiPathScanner
 * @see WhitelistRedisReporter
 */
@AutoConfiguration
@EnableConfigurationProperties({WhitelistReportProperties.class, WhitelistRedisProperties.class})
public class WhitelistAutoConfiguration {

    /**
     * 创建公开 API 路径扫描器 Bean。
     * <p>
     * 扫描 Spring MVC 中所有带有公开注解的 Controller 方法，
     * 提取其请求路径用于白名单上报。
     * </p>
     *
     * @param handlerMapping Spring MVC 的请求映射处理器，包含所有已注册的接口路径
     * @return PublicApiPathScanner 实例
     */
    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnProperty(name = "instancescale.whitelist.report.enabled", havingValue = "true")
    public PublicApiPathScanner publicApiPathScanner(RequestMappingHandlerMapping handlerMapping) {
        return new PublicApiPathScanner(handlerMapping);
    }

    /**
     * 创建白名单 Redis 上报器 Bean。
     * <p>
     * 在应用启动就绪后，自动将扫描到的公开 API 路径上报到 Redis，
     * 供网关或认证中心进行白名单校验。
     * </p>
     *
     * @param stringRedisTemplate Redis 字符串模板，用于操作 Redis
     * @param publicApiPathScanner API 路径扫描器，用于发现公开接口
     * @param reportProperties     上报配置属性
     * @return WhitelistRedisReporter 实例
     */
    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnProperty(name = "instancescale.whitelist.report.enabled", havingValue = "true")
    public WhitelistRedisReporter whitelistRedisReporter(
            StringRedisTemplate stringRedisTemplate,
            PublicApiPathScanner publicApiPathScanner,
            WhitelistReportProperties reportProperties) {
        return new WhitelistRedisReporter(stringRedisTemplate, publicApiPathScanner, reportProperties);
    }
}
