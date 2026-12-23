package com.instancescale.template.config;

import com.instancescale.cache.config.CacheConfigurationProvider;
import com.instancescale.template.dto.res.user.UserApiResDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * 缓存配置提供者。
 * <p>
 * 定义应用中使用的所有缓存。
 * 框架会自动创建对应的 Redis 缓存，并支持集群同步。
 * </p>
 */
@Configuration
@RequiredArgsConstructor
public class UserCacheConfigProvider implements CacheConfigurationProvider {

    @Override
    public List<CacheDefinition> getCacheDefinitions() {
        return List.of(
                CacheDefinition.of("USER_BY_ID", UserApiResDTO.class),
                CacheDefinition.of("USER_BY_USER_NO", UserApiResDTO.class),
                CacheDefinition.of("USER_BY_PHONE", UserApiResDTO.class),
                CacheDefinition.ofList("USER_LIST", UserApiResDTO.class)
        );
    }
}
