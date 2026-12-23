package com.instancescale.cache.serializer;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.type.TypeFactory;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.SerializationException;

import java.io.IOException;

/**
 * 带类型信息的 JSON Redis 序列化器
 *
 * <p>解决 Spring Cache + Redis 场景下泛型擦除导致的反序列化问题。
 * 标准的 Jackson2JsonRedisSerializer 在反序列化时会丢失泛型类型信息，
 * 导致反序列化为 LinkedHashMap 而非实际类型。</p>
 *
 * <p>本序列化器通过预注册 JavaType（包含完整的泛型信息），
 * 在反序列化时能正确还原 List&lt;UserDTO&gt; 等复杂泛型类型。</p>
 *
 * <p>使用场景：</p>
 * <ul>
 *   <li>普通类型：new TypedJsonRedisSerializer(objectMapper, UserDTO.class)</li>
 *   <li>List 类型：new TypedJsonRedisSerializer(objectMapper, List.class, UserDTO.class)</li>
 *   <li>Map 类型：通过 JavaType 构造器传入完整的 Map&lt;String, ConfigDTO&gt; 类型</li>
 * </ul>
 *
 * @param <T> 序列化/反序列化的值类型
 */
public class TypedJsonRedisSerializer<T> implements RedisSerializer<T> {

    /** Jackson ObjectMapper，用于 JSON 序列化/反序列化 */
    private final ObjectMapper objectMapper;

    /** 完整的 Java 类型信息（包含泛型参数） */
    private final JavaType javaType;

    /**
     * 构造函数 - 通过 JavaType 创建
     *
     * @param objectMapper ObjectMapper 实例（为 null 时自动创建默认实例）
     * @param javaType     完整的 Java 类型信息
     */
    public TypedJsonRedisSerializer(ObjectMapper objectMapper, JavaType javaType) {
        this.objectMapper = objectMapper != null ? objectMapper : RedisCacheObjectMapperFactory.build(null);
        this.javaType = javaType;
    }

    /**
     * 构造函数 - 通过集合类型和元素类型创建
     *
     * <p>适用于 List&lt;E&gt;、Set&lt;E&gt; 等参数化集合类型。</p>
     *
     * @param objectMapper   ObjectMapper 实例
     * @param collectionClazz 集合类型（如 List.class）
     * @param elementClazz    元素类型（如 UserDTO.class）
     */
    public TypedJsonRedisSerializer(ObjectMapper objectMapper, Class<?> collectionClazz, Class<?> elementClazz) {
        this.objectMapper = objectMapper != null ? objectMapper : RedisCacheObjectMapperFactory.build(null);
        // 构造参数化类型，如 List<UserDTO>
        this.javaType = this.objectMapper.getTypeFactory().constructParametricType(collectionClazz, elementClazz);
    }

    /**
     * 序列化：将对象转换为 JSON 字节数组
     *
     * @param value 待序列化的对象
     * @return JSON 字节数组
     * @throws SerializationException 序列化失败时抛出
     */
    @Override
    public byte[] serialize(T value) throws SerializationException {
        if (value == null) {
            return new byte[0];
        }
        try {
            return objectMapper.writeValueAsBytes(value);
        } catch (JacksonException e) {
            throw new SerializationException("JSON 序列化失败：" + e.getMessage(), e);
        }
    }

    /**
     * 反序列化：将 JSON 字节数组转换为对象
     *
     * <p>关键点：使用预注册的 javaType 进行反序列化，
     * 保留完整的泛型类型信息，避免类型擦除问题。</p>
     *
     * @param bytes JSON 字节数组
     * @return 反序列化后的对象
     * @throws SerializationException 反序列化失败时抛出
     */
    @Override
    @SuppressWarnings("unchecked")
    public T deserialize(byte[] bytes) throws SerializationException {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        try {
            // 使用预注册的 javaType 进行反序列化，保留泛型信息
            return (T)objectMapper.readValue(bytes, javaType);
        } catch (Exception e) {
            throw new SerializationException("JSON 反序列化失败：" + e.getMessage(), e);
        }
    }
}
