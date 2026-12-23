package com.instancescale.cache.serializer;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Redis 缓存 ObjectMapper 工厂
 *
 * <p>负责创建和配置用于 Redis 缓存序列化的 Jackson ObjectMapper 实例。</p>
 *
 * <p>核心功能：</p>
 * <ul>
 *   <li>自动发现并注册 Jackson 模块</li>
 *   <li>注册自定义的 RedisTemporalJsonModule（时间类型毫秒序列化）</li>
 *   <li>支持基于已有 ObjectMapper 扩展（rebuild 模式）</li>
 * </ul>
 *
 * <p>使用方式：</p>
 * <ul>
 *   <li>build(null) - 创建全新的 ObjectMapper 并注册所有模块</li>
 *   <li>build(existingMapper) - 基于现有 ObjectMapper 扩展，保持原有配置</li>
 * </ul>
 */
public class RedisCacheObjectMapperFactory {

    /**
     * 构建 Redis 缓存专用的 ObjectMapper
     *
     * @param base 基础 ObjectMapper（可为 null）
     * @return 配置好的 ObjectMapper 实例
     */
    public static ObjectMapper build(ObjectMapper base) {
        if (base == null) {
            // Jackson 3 的 ObjectMapper 不可变，通过 JsonMapper.builder 组装配置
            return JsonMapper.builder()
                    .findAndAddModules()
                    .addModule(new RedisTemporalJsonModule())
                    .build();
        }
        // 基于现有实例扩展：rebuild 保留原有配置，添加时间类型模块
        return base.rebuild()
                .addModule(new RedisTemporalJsonModule())
                .build();
    }
}
