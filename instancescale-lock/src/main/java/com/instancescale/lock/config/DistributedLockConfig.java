package com.instancescale.lock.config;

import com.instancescale.lock.aspect.DistributedLockAspect;
import com.instancescale.lock.aspect.PreventDuplicationAspect;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/**
 * 分布式锁模块自动配置。
 * <p>
 * Redisson 可用时默认注册 {@link DistributedLockAspect} 与 {@link PreventDuplicationAspect}。
 * 前缀优先读取显式配置的 {@code instancescale.lock.*}，其次兼容旧键
 * {@code spring.redis.key.prefix.*}，都未配置时使用 {@code dl:} / {@code pd:}。
 * </p>
 */
@Slf4j
@AutoConfiguration
@RequiredArgsConstructor
@ConditionalOnClass(RedissonClient.class)
@AutoConfigureAfter(name = {
        "org.redisson.spring.starter.RedissonAutoConfigurationV2",
        "org.redisson.spring.starter.RedissonAutoConfigurationV4"
})
@EnableConfigurationProperties(RedisKeyPrefixProperties.class)
public class DistributedLockConfig {

    private final Environment environment;

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    public DistributedLockAspect distributedLockAspect(RedissonClient redissonClient) {
        String prefix = resolvePrefix(
                "instancescale.lock.distributed-lock-prefix",
                "spring.redis.key.prefix.distributedLock",
                "dl:");
        log.info("Creating DistributedLockAspect with prefix: {}", prefix);
        return new DistributedLockAspect(prefix, redissonClient);
    }

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    public PreventDuplicationAspect preventDuplicationAspect(RedissonClient redissonClient) {
        String prefix = resolvePrefix(
                "instancescale.lock.prevent-duplication-prefix",
                "spring.redis.key.prefix.preventDuplication",
                "pd:");
        log.info("Creating PreventDuplicationAspect with prefix: {}", prefix);
        return new PreventDuplicationAspect(prefix, redissonClient);
    }

    /**
     * 只把环境里真正写过的键当作配置，避免属性类默认值盖住旧键。
     */
    private String resolvePrefix(String primaryKey, String legacyKey, String fallback) {
        String primary = environment.getProperty(primaryKey);
        if (StringUtils.hasText(primary)) {
            return primary;
        }
        String legacy = environment.getProperty(legacyKey);
        if (StringUtils.hasText(legacy)) {
            return legacy;
        }
        return fallback;
    }
}
