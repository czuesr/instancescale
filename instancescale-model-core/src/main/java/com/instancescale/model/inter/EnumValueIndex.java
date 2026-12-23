package com.instancescale.model.inter;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 枚举值索引缓存管理类。
 * <p>
 * 使用 ConcurrentHashMap 缓存枚举类到其值/描述索引映射的转换结果，
 * 避免每次查询都遍历枚举数组，显著提升枚举查找性能。
 * 线程安全，支持懒加载初始化。
 * </p>
 *
 * <p>内部维护四个缓存映射：</p>
 * <ul>
 *   <li>{@link #BYTE_BY_VALUE} - Byte类型值 → BaseByteEnum枚举的索引</li>
 *   <li>{@link #STRING_BY_VALUE} - String类型值 → BaseStringEnum枚举的索引</li>
 *   <li>{@link #BYTE_BY_DESC} - 描述信息 → BaseByteEnum枚举的索引</li>
 *   <li>{@link #STRING_BY_DESC} - 描述信息 → BaseStringEnum枚举的索引</li>
 * </ul>
 *
 * @author InstanceScale
 */
final class EnumValueIndex {

    /**
     * Byte类型枚举值索引：枚举类 → (Byte值 → BaseByteEnum实例) 的映射。
     * <p>用于通过 Byte 类型的值快速查找对应的 BaseByteEnum 枚举实例。</p>
     */
    static final ConcurrentHashMap<Class<?>, Map<Byte, BaseByteEnum>> BYTE_BY_VALUE = new ConcurrentHashMap<>();

    /**
     * String类型枚举值索引：枚举类 → (String值 → BaseStringEnum实例) 的映射。
     * <p>用于通过 String 类型的值快速查找对应的 BaseStringEnum 枚举实例。</p>
     */
    static final ConcurrentHashMap<Class<?>, Map<String, BaseStringEnum>> STRING_BY_VALUE = new ConcurrentHashMap<>();

    /**
     * BaseByteEnum描述索引：枚举类 → (描述 → BaseByteEnum实例) 的映射。
     * <p>用于通过描述信息反向查找 BaseByteEnum 枚举实例。</p>
     */
    static final ConcurrentHashMap<Class<?>, Map<String, BaseByteEnum>> BYTE_BY_DESC = new ConcurrentHashMap<>();

    /**
     * BaseStringEnum描述索引：枚举类 → (描述 → BaseStringEnum实例) 的映射。
     * <p>用于通过描述信息反向查找 BaseStringEnum 枚举实例。</p>
     */
    static final ConcurrentHashMap<Class<?>, Map<String, BaseStringEnum>> STRING_BY_DESC = new ConcurrentHashMap<>();

    /**
     * 私有构造方法，防止实例化。
     * <p>该类仅作为静态常量和静态方法的容器。</p>
     */
    private EnumValueIndex() {
    }
}