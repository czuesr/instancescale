package com.instancescale.lock.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 分布式锁 Key 前缀。
 * <p>
 * 默认绑定 {@code instancescale.lock}。旧配置 {@code spring.redis.key.prefix.*}
 * 仍可由 {@link DistributedLockConfig} 读取，避免已有服务升级后切面消失。
 * </p>
 */
@Data
@ConfigurationProperties(prefix = "instancescale.lock")
public class RedisKeyPrefixProperties {

    /**
     * 分布式锁 Key 前缀。配置项: {@code instancescale.lock.distributed-lock-prefix}
     */
    private String distributedLockPrefix = "dl:";

    /**
     * 防重复提交 Key 前缀。配置项: {@code instancescale.lock.prevent-duplication-prefix}
     */
    private String preventDuplicationPrefix = "pd:";
}
