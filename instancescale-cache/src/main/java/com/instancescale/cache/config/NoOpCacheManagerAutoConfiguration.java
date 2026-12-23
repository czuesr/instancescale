package com.instancescale.cache.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.CacheManager;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 缓存禁用时的自动配置。
 *
 * <p>独立于 {@link CacheManagerAutoConfiguration}：后者在
 * {@code instancescale.cache.enabled=true}（缺省）时才加载，类上的条件会使嵌套的
 * {@code havingValue=false} Bean 永远无法注册。</p>
 *
 * <p>当 {@code instancescale.cache.enabled=false} 时注册 {@link NoOpCacheManager}，
 * 所有缓存操作变为无操作。</p>
 */
@Slf4j
@AutoConfiguration
@ConditionalOnProperty(prefix = "instancescale.cache", name = "enabled", havingValue = "false")
public class NoOpCacheManagerAutoConfiguration {

    /**
     * 创建空操作缓存管理器（缓存禁用时）。
     *
     * @return NoOpCacheManager 实例
     */
    @Bean
    @Primary
    @ConditionalOnMissingBean(CacheManager.class)
    public CacheManager noOpCacheManager() {
        log.warn("缓存已禁用，使用 NoOpCacheManager");
        return new NoOpCacheManager();
    }
}
