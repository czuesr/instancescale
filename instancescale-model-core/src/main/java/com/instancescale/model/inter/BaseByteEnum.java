package com.instancescale.model.inter;

import com.instancescale.model.errorcode.BaseErrorCode;
import com.instancescale.model.exception.InstanceScaleException;

import java.util.Map;
import java.util.HashMap;
import java.util.Collections;

/**
 * Byte类型枚举值查找接口。
 * <p>
 * 所有值为 Byte 类型的枚举都应实现此接口，提供通过值（value）或描述（desc）
 * 快速查找枚举实例的能力。适用于状态码、类型码等使用 Byte 存储的枚举场景。
 * 查找结果通过 {@link EnumValueIndex} 缓存，避免重复构建索引。
 * </p>
 *
 * <p>使用示例：</p>
 * <pre>
 * public enum Gender implements BaseByteEnum {
 *     MALE((byte) 1, "男"),
 *     FEMALE((byte) 2, "女");
 *
 *     private final Byte value;
 *     private final String desc;
 *
 *     Gender(Byte value, String desc) {
 *         this.value = value;
 *         this.desc = desc;
 *     }
 *
 *     public Byte getValue() { return value; }
 *     public String getDesc() { return desc; }
 * }
 *
 * // 通过值查找
 * Gender gender = BaseByteEnum.getByValue(Gender.class, (byte) 1);
 *
 * // 通过值查找（找不到则抛异常）
 * Gender gender = BaseByteEnum.requireByValue(Gender.class, (byte) 1,
 *     BaseErrorCode.INVALID_PARAMETER, "未知的性别编码：");
 * </pre>
 */
public interface BaseByteEnum {

    /**
     * 获取枚举的 Byte 类型值标识。
     *
     * @return 枚举值（Byte类型）
     */
    Byte getValue();

    /**
     * 获取枚举的描述信息。
     *
     * @return 枚举描述字符串
     */
    String getDesc();

    /**
     * 通过 Byte 值查找枚举实例（允许返回 null）。
     *
     * @param <E>       枚举类型，必须实现 BaseByteEnum
     * @param enumClass 枚举类的 Class 对象
     * @param value     要查找的 Byte 值
     * @return 匹配的枚举实例，未找到时返回 null
     */
    static <E extends Enum<E> & BaseByteEnum> E getByValue(Class<E> enumClass, Byte value) {
        if (value == null || enumClass == null) {
            return null;
        } else {
            // 使用 computeIfAbsent 懒加载构建索引，线程安全
            Map<Byte, BaseByteEnum> index = (Map<Byte, BaseByteEnum>) EnumValueIndex.BYTE_BY_VALUE.computeIfAbsent(enumClass, BaseByteEnum::buildByteValueIndex);
            return (E) index.get(value);
        }
    }

    /**
     * 通过 Byte 值查找枚举实例（找不到时抛出异常）。
     *
     * @param <E>                   枚举类型，必须实现 BaseByteEnum
     * @param enumClass             枚举类的 Class 对象
     * @param value                 要查找的 Byte 值
     * @param errorCode             查找失败时抛出的异常错误码
     * @param illegalMessagePrefix  异常消息前缀，后拼接实际传入的值
     * @return 匹配的枚举实例
     * @throws InstanceScaleException 当找不到匹配的枚举实例时抛出
     */
    static <E extends Enum<E> & BaseByteEnum> E requireByValue(Class<E> enumClass, Byte value, BaseErrorCode errorCode, String illegalMessagePrefix) {
        if (value == null || enumClass == null) {
            return null;
        } else {
            E resolved = getByValue(enumClass, value);
            if (resolved == null) {
                // 找不到对应枚举值时抛出业务异常
                throw new InstanceScaleException(errorCode, illegalMessagePrefix + value);
            } else {
                return resolved;
            }
        }
    }

    /**
     * 通过描述查找枚举实例（允许返回 null）。
     *
     * @param <E>       枚举类型，必须实现 BaseByteEnum
     * @param enumClass 枚举类的 Class 对象
     * @param desc      要查找的枚举描述
     * @return 匹配的枚举实例，未找到时返回 null
     */
    static <E extends Enum<E> & BaseByteEnum> E getByDesc(Class<E> enumClass, String desc) {
        if (desc == null || enumClass == null) {
            return null;
        } else {
            Map<String, BaseByteEnum> index = (Map<String, BaseByteEnum>) EnumValueIndex.BYTE_BY_DESC.computeIfAbsent(enumClass, BaseByteEnum::buildByteDescIndex);
            return (E) index.get(desc);
        }
    }

    /**
     * 通过描述查找枚举实例（找不到时抛出异常）。
     *
     * @param <E>                   枚举类型，必须实现 BaseByteEnum
     * @param enumClass             枚举类的 Class 对象
     * @param desc                  要查找的枚举描述
     * @param errorCode             查找失败时抛出的异常错误码
     * @param illegalMessagePrefix  异常消息前缀，后拼接实际传入的描述
     * @return 匹配的枚举实例
     * @throws InstanceScaleException 当找不到匹配的枚举实例时抛出
     */
    static <E extends Enum<E> & BaseByteEnum> E requireByDesc(Class<E> enumClass, String desc, BaseErrorCode errorCode, String illegalMessagePrefix) {
        if (desc == null || enumClass == null) {
            return null;
        } else {
            E resolved = getByDesc(enumClass, desc);
            if (resolved == null) {
                throw new InstanceScaleException(errorCode, illegalMessagePrefix + desc);
            } else {
                return resolved;
            }
        }
    }

    /**
     * 构建 Byte 值 → 枚举实例的索引映射。
     * <p>
     * 遍历枚举类的所有常量，以 value 为 key 存入 HashMap。
     * HashMap 初始容量按 0.75 负载因子反算，避免扩容。
     * </p>
     *
     * @param enumClass 枚举类的 Class 对象
     * @return 不可变的索引映射，非枚举类或无常量时返回空 Map
     */
    private static Map<Byte, BaseByteEnum> buildByteValueIndex(Class<?> enumClass) {
        if (!enumClass.isEnum()) {
            return Map.of();
        } else {
            Enum<?>[] constants = (Enum[]) enumClass.getEnumConstants();
            if (constants != null && constants.length != 0) {
                // 按负载因子 0.75 反算初始容量，减少 HashMap 扩容次数
                Map<Byte, BaseByteEnum> map = new HashMap(Math.max(16, (int) ((float) constants.length / 0.75F) + 1));
                Enum<?>[] var5 = constants;
                int var6 = constants.length;

                for(int var7 = 0; var7 < var6; ++var7) {
                    Enum<?> c = var5[var7];
                    BaseByteEnum e = (BaseByteEnum) c;
                    Byte k = e.getValue();
                    if (k != null) {
                        // putIfAbsent 保证先注册的枚举值优先
                        map.putIfAbsent(k, e);
                    }
                }

                return map.isEmpty() ? Map.of() : Collections.unmodifiableMap(map);
            } else {
                return Map.of();
            }
        }
    }

    /**
     * 构建 描述 → 枚举实例的索引映射。
     * <p>
     * 遍历枚举类的所有常量，以 desc 为 key 存入 HashMap。
     * 用于通过中文描述反向查找枚举实例。
     * </p>
     *
     * @param enumClass 枚举类的 Class 对象
     * @return 不可变的索引映射，非枚举类或无常量时返回空 Map
     */
    private static Map<String, BaseByteEnum> buildByteDescIndex(Class<?> enumClass) {
        if (!enumClass.isEnum()) {
            return Map.of();
        } else {
            Enum<?>[] constants = (Enum[]) enumClass.getEnumConstants();
            if (constants != null && constants.length != 0) {
                Map<String, BaseByteEnum> map = new HashMap(Math.max(16, (int) ((float) constants.length / 0.75F) + 1));
                for (Enum<?> c : constants) {
                    BaseByteEnum e = (BaseByteEnum) c;
                    String d = e.getDesc();
                    if (d != null) {
                        map.putIfAbsent(d, e);
                    }
                }
                return map.isEmpty() ? Map.of() : Collections.unmodifiableMap(map);
            } else {
                return Map.of();
            }
        }
    }
}
