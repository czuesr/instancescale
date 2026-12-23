package com.instancescale.feign.config;

import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.lang.reflect.InvocationTargetException;


/**
 * 全局兜底降级子上下文配置
 * ============================================================
 * 被 FeignGlobalNullFallbackSpecificationConfiguration 注册到每个 Feign Client 的子上下文。
 *
 * 工作机制：
 * 1. Spring Cloud OpenFeign 为每个 @FeignClient 创建独立的子 ApplicationContext
 * 2. FeignGlobalNullFallbackSpecificationConfiguration 将本配置类注入到每个子上下文
 * 3. 本配置类中的 BeanPostProcessor 会拦截 FeignClientFactoryBean 的初始化
 * 4. 为未配置 fallback/fallbackFactory 的 Feign Client 自动注入 TypedNullFallbackFactory
 *
 * 为什么需要 BeanPostProcessor：
 * Spring Cloud OpenFeign 在创建 Feign Client 代理时，
 * 会检查是否配置了 fallback 或 fallbackFactory。
 * 如果未配置，调用失败时会直接抛出异常。
 * 本配置通过 BeanPostProcessor 在初始化前注入兜底降级工厂，
 * 确保所有 Feign 调用都有安全的降级处理（返回类型安全的默认值）。
 *
 * 降级策略优先级：
 * 1. @FeignFallback 标注的方法级降级（最高优先级）
 * 2. @FeignClient(fallbackFactory=...) 配置的降级工厂
 * 3. TypedNullFallbackFactory 全局兜底降级（最低优先级，本配置实现）
 *
 * @author chenhuaijie
 */
@Configuration(proxyBeanMethods = false)
public class FeignGlobalNullFallbackChildConfiguration {

    /**
     * 注册全局兜底降级 BeanPostProcessor
     * 该处理器会在每个 Feign Client 的子上下文中生效，
     * 拦截 FeignClientFactoryBean 的初始化并注入兜底降级工厂。
     */
    @Bean
    public FeignGlobalNullFallbackBeanPostProcessor feignGlobalNullFallbackBeanPostProcessor() {
        return new FeignGlobalNullFallbackBeanPostProcessor();
    }
}
