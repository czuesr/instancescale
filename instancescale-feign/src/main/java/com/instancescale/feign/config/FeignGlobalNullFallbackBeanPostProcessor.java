package com.instancescale.feign.config;

import com.instancescale.feign.annotation.FeignFallback;
import com.instancescale.feign.fallback.TypedNullFallbackFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.cloud.openfeign.FeignClientFactoryBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.Ordered;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Feign 全局兜底降级 BeanPostProcessor
 * ============================================================
 * 在每个 Feign Client 的子上下文中执行，拦截 FeignClientFactoryBean 的初始化，
 * 为未配置 fallback/fallbackFactory 的 Feign Client 自动注入 TypedNullFallbackFactory。
 *
 * 拦截逻辑：
 * ┌──────────────────────────────────────────────────────────┐
 * │  1. 检查 Bean 是否为 FeignClientFactoryBean               │
 * │  2. 检查该 Client 是否已配置 fallback 或 fallbackFactory  │
 * │     - 如果已配置 → 跳过，保留用户的自定义降级              │
 * │     - 如果未配置 → 继续处理                               │
 * │  3. 在子上下文中注册 TypedNullFallbackFactory Bean        │
 * │  4. 设置 factory.setFallbackFactory(TypedNullFallbackFactory)│
 * └──────────────────────────────────────────────────────────┘
 *
 * 优先级（Ordered.LOWEST_PRECEDENCE）：
 * 设置为最低优先级，确保在所有其他 BeanPostProcessor 之后执行，
 * 这样可以获取到 FeignClientFactoryBean 的完整配置信息。
 *
 * 为什么使用 BeanDefinitionRegistry 而非直接 @Bean：
 * Feign Client 的子上下文是独立的 ApplicationContext，
 * 需要动态向其中注册 BeanDefinition，而非在父上下文注册。
 *
 * @author chenhuaijie
 */
@Slf4j
@RequiredArgsConstructor
public class FeignGlobalNullFallbackBeanPostProcessor implements BeanPostProcessor, Ordered {

    /** 兜底降级工厂在子上下文中的 Bean 名称（全局唯一） */
    static final String FALLBACK_BEAN_NAME = "instancescale.typedNullFallbackFactory";

    /**
     * Bean 初始化前拦截
     * 检测 FeignClientFactoryBean，为其注入全局兜底降级工厂。
     */
    /**
     * Bean 初始化前拦截
     * 【核心逻辑】检测 FeignClientFactoryBean，为其注入全局兜底降级工厂
     *
     * 拦截流程：
     * 1. 检查 Bean 类型：只处理 FeignClientFactoryBean（Spring Cloud OpenFeign 创建 @FeignClient 代理的工厂类）
     * 2. 检查 fallback 配置：如果用户已配置 fallback 或 fallbackFactory，跳过（尊重用户配置优先级）
     * 3. 获取子上下文：Feign Client 的子上下文是独立的 ApplicationContext，需要动态注入
     * 4. 注册 TypedNullFallbackFactory：在子上下文中注册兜底降级工厂 Bean
     * 5. 设置 fallbackFactory：将 TypedNullFallbackFactory 设置到 FeignClientFactoryBean
     */
    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) throws BeansException {
        // 仅处理 FeignClientFactoryBean（Spring Cloud OpenFeign 创建 @FeignClient 代理的工厂类）
        if (!(bean instanceof FeignClientFactoryBean factory)) {
            return bean;
        }
        // 如果用户已配置 fallback 或 fallbackFactory，跳过自动注入（尊重用户配置优先级）
        // 降级策略优先级：@FeignFallback > @FeignClient(fallbackFactory) > TypedNullFallbackFactory
        if (factory.getFallback() != void.class || factory.getFallbackFactory() != void.class) {
            return bean;
        }
        ApplicationContext ctx = factory.getApplicationContext();
        if (!(ctx instanceof ConfigurableApplicationContext configurable)) {
            return bean;
        }
        // 获取子上下文的 BeanDefinitionRegistry，用于动态注册 Bean
        BeanDefinitionRegistry registry = (BeanDefinitionRegistry) configurable.getBeanFactory();
        // 每个子上下文只注册一次（通过 BeanDefinition 名称去重）
        if (!registry.containsBeanDefinition(FALLBACK_BEAN_NAME)) {
            // 向子上下文注册 TypedNullFallbackFactory Bean
            // addConstructorArgValue：传入 Feign 接口类型和远程服务名称
            registry.registerBeanDefinition(
                    FALLBACK_BEAN_NAME,
                    BeanDefinitionBuilder.genericBeanDefinition(TypedNullFallbackFactory.class)
                            .addConstructorArgValue(factory.getType())     // Feign 接口类型（如 OrderService.class）
                            .addConstructorArgValue(factory.getName())     // 远程服务名称（@FeignClient 的 name）
                            .getBeanDefinition());
        }
        // 设置降级工厂：Spring Cloud OpenFeign 会在 Feign 调用失败时调用此工厂创建降级实例
        factory.setFallbackFactory(TypedNullFallbackFactory.class);
        return bean;
    }

    /**
     * 返回最低优先级，确保在所有其他 BeanPostProcessor 之后执行
     */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
