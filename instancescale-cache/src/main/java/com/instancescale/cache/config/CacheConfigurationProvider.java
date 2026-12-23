package com.instancescale.cache.config;

import lombok.RequiredArgsConstructor;

import java.util.List;

/**
 * 缓存配置提供者接口
 *
 * <p>业务模块通过实现此接口，向框架注册缓存名称及其值类型信息。
 * 框架根据这些类型定义创建带泛型支持的 Redis JSON 序列化器，
 * 解决 Jackson 反序列化时泛型擦除导致的类型丢失问题。</p>
 *
 * <p>使用方式：业务模块实现此接口并注册为 Spring Bean，例如：</p>
 * <pre>
 * {@literal @}Component
 * public class MyCacheConfig implements CacheConfigurationProvider {
 *     {@literal @}Override
 *     public List&lt;CacheDefinition&gt; getCacheDefinitions() {
 *         return List.of(
 *             CacheDefinition.of("user", UserDTO.class),
 *             CacheDefinition.ofList("userRoles", String.class),
 *             CacheDefinition.ofMap("configMap", Map.class, ConfigDTO.class)
 *         );
 *     }
 * }
 * </pre>
 *
 * @see CacheDefinition
 */
public interface CacheConfigurationProvider {

    /**
     * 获取所有缓存定义列表
     *
     * @return 缓存定义列表
     */
    List<CacheDefinition> getCacheDefinitions();

    /**
     * 缓存定义
     *
     * <p>描述一个缓存名称及其值类型信息，用于创建正确的 Redis 序列化器。</p>
     *
     * <p>支持三种类型：</p>
     * <ul>
     *   <li>普通类型：UserDTO.class</li>
     *   <li>List 类型：List&lt;String&gt;，需要指定 elementClass</li>
     *   <li>Map 类型：Map&lt;K, V&gt;，需要指定 valueType</li>
     * </ul>
     */
    class CacheDefinition {
        /** 缓存名称（对应 @Cacheable 注解的 value） */
        private final String cacheName;

        /** 值类型（List 类型时为 List.class） */
        private final Class<?> valueType;

        /** 元素类型（仅 List 类型时使用，如 String.class） */
        private final Class<?> elementType;

        /** 是否为 List 类型缓存 */
        private final boolean isList;

        /**
         * 构造函数
         *
         * @param cacheName  缓存名称
         * @param valueType  值类型
         * @param elementType 元素类型（List 类型时使用）
         * @param isList     是否为 List 类型
         */
        public CacheDefinition(String cacheName, Class<?> valueType, Class<?> elementType, boolean isList) {
            this.cacheName = cacheName;
            this.valueType = valueType;
            this.elementType = elementType;
            this.isList = isList;
        }

        /**
         * 创建普通类型缓存定义
         *
         * @param cacheName 缓存名称
         * @param valueType 值类型
         * @return 缓存定义
         */
        public static CacheDefinition of(String cacheName, Class<?> valueType) {
            return new CacheDefinition(cacheName, valueType, null, false);
        }

        /**
         * 创建 List 类型缓存定义
         *
         * @param cacheName    缓存名称
         * @param elementType List 元素类型
         * @return List 类型的缓存定义
         */
        public static CacheDefinition ofList(String cacheName, Class<?> elementType) {
            return new CacheDefinition(cacheName, List.class, elementType, true);
        }

        /**
         * 创建 Map 类型缓存定义
         *
         * @param cacheName 缓存名称
         * @param mapType   Map 类型
         * @param valueType Map 值类型
         * @return Map 类型的缓存定义
         */
        public static CacheDefinition ofMap(String cacheName, Class<?> mapType, Class<?> valueType) {
            return new CacheDefinition(cacheName, mapType, valueType, false);
        }

        /**
         * 获取缓存名称
         *
         * @return 缓存名称
         */
        public String getCacheName() {
            return cacheName;
        }

        /**
         * 获取值类型
         *
         * @return 值类型
         */
        public Class<?> getValueType() {
            return valueType;
        }

        /**
         * 获取元素类型（仅 List 类型有值）
         *
         * @return 元素类型
         */
        public Class<?> getElementType() {
            return elementType;
        }

        /**
         * 是否为 List 类型缓存
         *
         * @return true 表示是 List 类型
         */
        public boolean isList() {
            return isList;
        }
    }
}
