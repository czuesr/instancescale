package com.instancescale.tenant.config;

import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.instancescale.tenant.aspect.IgnoreTenantAspect;
import com.instancescale.tenant.handler.DefaultTenantLineHandler;
import com.instancescale.tenant.handler.ThreadLocalTenantIdProvider;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * 多租户模块自动配置。
 * <p>
 * 扩展模块，默认关闭。启用：{@code instancescale.tenant.enabled=true}。
 * </p>
 */
@AutoConfiguration
@EnableAspectJAutoProxy
@ConditionalOnProperty(name = "instancescale.tenant.enabled", havingValue = "true", matchIfMissing = false)
public class TenantAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(DefaultTenantLineHandler.TenantIdProvider.class)
    public ThreadLocalTenantIdProvider tenantIdProvider() {
        return new ThreadLocalTenantIdProvider();
    }

    @Bean
    @ConditionalOnMissingBean
    public IgnoreTenantAspect ignoreTenantAspect() {
        return new IgnoreTenantAspect();
    }

    @Bean
    @ConditionalOnMissingBean(MybatisPlusInterceptor.class)
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        return new MybatisPlusInterceptor();
    }

    @Bean
    public BeanPostProcessor tenantMybatisPlusRegistrar(DefaultTenantLineHandler.TenantIdProvider provider) {
        DefaultTenantLineHandler handler = new DefaultTenantLineHandler("tenant_id", provider);
        TenantLineInnerInterceptor tenantInterceptor = new TenantLineInnerInterceptor(handler);
        Set<MybatisPlusInterceptor> registered =
                Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
                if (bean instanceof MybatisPlusInterceptor interceptor && registered.add(interceptor)) {
                    interceptor.addInnerInterceptor(tenantInterceptor);
                }
                return bean;
            }
        };
    }
}
