package com.instancescale.common.config;

import com.instancescale.common.web.intercepter.AdminContextInterceptor;
import com.instancescale.common.web.intercepter.RequireUserLoginInterceptor;
import com.instancescale.common.web.intercepter.UserContextInterceptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 用户上下文自动配置类，负责注册和配置用户/管理员上下文拦截器。
 *
 * <p>该配置类实现了 {@link WebMvcConfigurer}，自动将 {@link UserContextInterceptor}
 * 和 {@link AdminContextInterceptor} 注册到 Spring MVC 的拦截器链中。</p>
 *
 * <p>配置说明：</p>
 * <ul>
 *     <li>通过配置 {@code instancescale.common.context.enabled=false} 可以禁用上下文拦截器</li>
 *     <li>默认启用（matchIfMissing = true）</li>
 *     <li>用户上下文拦截器拦截所有请求路径（/**）</li>
 *     <li>管理员上下文拦截器仅拦截 /admin/** 路径</li>
 * </ul>
 *
 * <p><b>拦截器注册顺序：</b></p>
 * <ol>
 *     <li>用户上下文拦截器：最先执行，为所有请求设置用户上下文</li>
 *     <li>管理员上下文拦截器：仅对 /admin/** 路径执行，为管理员请求设置管理员上下文</li>
 * </ol>
 *
 * <p><b>配置示例（application.yml）：</b></p>
 * <pre>
 * instancescale:
 *   common:
 *     context:
 *       enabled: true  # 默认 true，设为 false 可禁用
 * </pre>
 *
 * <p><b>自动配置条件：</b></p>
 * <ul>
 *     <li>{@link ConditionalOnClass}：需要 Spring MVC 的 WebMvcConfigurer 类存在</li>
 *     <li>{@link ConditionalOnProperty}：通过配置属性控制是否启用</li>
 * </ul>
 *
 * @author InstanceScale
 * @see com.instancescale.common.web.intercepter.UserContextInterceptor
 * @see com.instancescale.common.web.intercepter.AdminContextInterceptor
 * @see com.instancescale.common.context.UserContext
 * @see com.instancescale.common.context.AdminContext
 */
@AutoConfiguration
@ConditionalOnClass(WebMvcConfigurer.class)
@ConditionalOnProperty(prefix = "instancescale.common.context", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ContextConfig implements WebMvcConfigurer {

    /** Blank disables gateway-token verification. */
    private final String gatewayToken;

    /** Default false: unsigned userNo cannot be spoofed. Gateway mode sets this true. */
    private final boolean bindUserNoHeader;

    public ContextConfig(@Value("${instancescale.security.gateway-token:}") String gatewayToken,
                         Environment environment) {
        this(gatewayToken, false, environment);
    }

    @Autowired
    public ContextConfig(@Value("${instancescale.security.gateway-token:}") String gatewayToken,
                         @Value("${instancescale.security.bind-user-no-header:false}") boolean bindUserNoHeader,
                         Environment environment) {
        this.gatewayToken = gatewayToken == null ? "" : gatewayToken.trim();
        this.bindUserNoHeader = bindUserNoHeader;
        if (environment.acceptsProfiles(Profiles.of("prod")) && this.bindUserNoHeader && this.gatewayToken.isEmpty()) {
            throw new IllegalStateException(
                    "instancescale.security.gateway-token must be set when spring profile prod is active");
        }
    }

    /**
     * 注册用户上下文拦截器 Bean。
     *
     * <p>创建 {@link UserContextInterceptor} 实例并注册为 Spring Bean。
     * 该拦截器负责从所有请求的请求头中解析用户信息并绑定到当前线程。</p>
     *
     * <p><b>拦截范围：</b>所有请求路径（/**）</p>
     *
     * <p><b>线程安全：</b>拦截器本身是无状态的，线程安全由 {@link com.instancescale.common.context.UserContext} 的 ThreadLocal 机制保证。</p>
     *
     * @return 新建的 {@link UserContextInterceptor} 实例
     * @see com.instancescale.common.web.intercepter.UserContextInterceptor
     */
    @Bean
    public UserContextInterceptor userContextInterceptor() {
        return new UserContextInterceptor(gatewayToken, bindUserNoHeader);
    }

    /**
     * 注册管理员上下文拦截器 Bean。
     *
     * <p>创建 {@link AdminContextInterceptor} 实例并注册为 Spring Bean。
     * 该拦截器负责从 /admin/** 路径的请求头中解析管理员信息并绑定到当前线程。</p>
     *
     * <p><b>拦截范围：</b>仅 /admin/** 路径</p>
     *
     * <p><b>线程安全：</b>拦截器本身是无状态的，线程安全由 {@link com.instancescale.common.context.AdminContext} 的 ThreadLocal 机制保证。</p>
     *
     * @return 新建的 {@link AdminContextInterceptor} 实例
     * @see com.instancescale.common.web.intercepter.AdminContextInterceptor
     */
    @Bean
    public AdminContextInterceptor adminContextInterceptor() {
        return new AdminContextInterceptor(gatewayToken, bindUserNoHeader);
    }

    @Bean
    public RequireUserLoginInterceptor requireUserLoginInterceptor() {
        return new RequireUserLoginInterceptor();
    }

    /**
     * 将拦截器注册到 Spring MVC 拦截器链中。
     *
     * <p>配置拦截器的拦截路径：</p>
     * <ul>
     *     <li>用户上下文拦截器：拦截所有请求路径（/**），为每个请求设置用户上下文</li>
     *     <li>管理员上下文拦截器：仅拦截 /admin/** 路径，为后台管理请求设置管理员上下文</li>
     * </ul>
     *
     * <p><b>执行顺序：</b>用户上下文拦截器先于管理员上下文拦截器执行。
     * 对于 /admin/** 路径的请求，会同时设置 UserContext 和 AdminContext。</p>
     *
     * <p><b>排除路径：</b>如需排除某些路径（如静态资源、健康检查等），
     * 可以在配置中通过 {@code excludePathPatterns} 进行排除。</p>
     *
     * @param registry 拦截器注册表
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 用户上下文拦截器：所有请求
        registry.addInterceptor(userContextInterceptor()).addPathPatterns("/**").order(0);
        // 管理员上下文拦截器：仅后台管理路径
        registry.addInterceptor(adminContextInterceptor()).addPathPatterns("/admin/**").order(0);
        // 登录令牌拦截器使用 order=1；这里放到其后，确保先绑定上下文再拒绝未登录请求。
        registry.addInterceptor(requireUserLoginInterceptor()).addPathPatterns("/**").order(2);
    }
}
