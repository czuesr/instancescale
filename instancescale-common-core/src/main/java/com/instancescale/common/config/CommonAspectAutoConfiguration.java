package com.instancescale.common.config;

import com.instancescale.common.aspect.RequireFunctionPermissionAspect;
import com.instancescale.common.aspect.RequireUserLoginAspect;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * 注册登录与功能权限切面。
 * <p>
 * 切面类本身不在业务包扫描范围内，必须由自动配置显式注册，
 * 否则 {@code @RequireUserLogin} / {@code @RequireFunctionPermission} 不会生效。
 * </p>
 */
@AutoConfiguration
@ConditionalOnClass(Aspect.class)
@ConditionalOnProperty(prefix = "instancescale.common.aspect", name = "enabled", havingValue = "true", matchIfMissing = true)
public class CommonAspectAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public RequireUserLoginAspect requireUserLoginAspect() {
        return new RequireUserLoginAspect();
    }

    @Bean
    @ConditionalOnMissingBean
    public RequireFunctionPermissionAspect requireFunctionPermissionAspect() {
        return new RequireFunctionPermissionAspect();
    }
}
