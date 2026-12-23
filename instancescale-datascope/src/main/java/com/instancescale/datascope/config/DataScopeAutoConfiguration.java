package com.instancescale.datascope.config;

import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.instancescale.datascope.interceptor.DataScopeInnerInterceptor;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * 数据权限自动配置。
 * <p>
 * 扩展模块，默认关闭。启用：{@code instancescale.datascope.enabled=true}。
 * 会把 {@link DataScopeInnerInterceptor} 挂到容器中的 {@link MybatisPlusInterceptor}。
 * </p>
 */
@AutoConfiguration
@ConditionalOnClass(name = "com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor")
@ConditionalOnProperty(name = "instancescale.datascope.enabled", havingValue = "true", matchIfMissing = false)
public class DataScopeAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(DataScopeInnerInterceptor.class)
    public DataScopeInnerInterceptor dataScopeInnerInterceptor() {
        return new DataScopeInnerInterceptor();
    }

    @Bean
    @ConditionalOnMissingBean(MybatisPlusInterceptor.class)
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        return new MybatisPlusInterceptor();
    }

    @Bean
    public BeanPostProcessor dataScopeMybatisPlusRegistrar(DataScopeInnerInterceptor dataScope) {
        Set<MybatisPlusInterceptor> registered =
                Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
                if (bean instanceof MybatisPlusInterceptor interceptor && registered.add(interceptor)) {
                    interceptor.addInnerInterceptor(dataScope);
                }
                return bean;
            }
        };
    }
}
