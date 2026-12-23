package com.instancescale.common.redis.template;

import org.springframework.data.redis.connection.DefaultStringRedisConnection;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * 自定义泛型 Redis 操作模板，Key 固定为 String 类型，Value 为 Object 类型。
 * <p>
 * 继承自 {@link RedisTemplate}，在标准 RedisTemplate 基础上做了以下定制：
 * </p>
 * <ul>
 *   <li>Key 和 HashKey 统一使用 {@link StringRedisSerializer} 序列化，保证 Key 的可读性</li>
 *   <li>Value 和 HashValue 使用可配置的 {@link RedisSerializer} 序列化，
 *       默认采用 Jackson/FastJSON/JDK/Protobuf 序列化器</li>
 *   <li>重写 {@link #preProcessConnection} 方法，将底层连接包装为
 *       {@link DefaultStringRedisConnection}，确保所有操作通过字符串连接执行</li>
 * </ul>
 *
 * @author InstanceScale
 * @date 2026/5/29  14:50
 * @see RedisTemplate
 */
public class ObjectRedisTemplate extends RedisTemplate<String, Object> {

    /**
     * 构造方法：仅配置序列化器，不设置连接工厂。
     * <p>适用于先创建模板实例、后续再注入连接工厂的场景。</p>
     *
     * @param redisSerializer Value 序列化器
     */
    public ObjectRedisTemplate(RedisSerializer redisSerializer) {
        // key 使用 String 序列化
        StringRedisSerializer stringSerializer = new StringRedisSerializer();
        setKeySerializer(stringSerializer);
        setHashKeySerializer(stringSerializer);
        // value 使用传入的 RedisSerializer 序列化
        setValueSerializer(redisSerializer);
        setHashValueSerializer(redisSerializer);
    }

    /**
     * 构造方法：同时配置序列化器和连接工厂。
     * <p>完成序列化器设置后自动调用 {@link #afterPropertiesSet()} 初始化模板。</p>
     *
     * @param connectionFactory Redis 连接工厂
     * @param redisSerializer    Value 序列化器
     */
    public ObjectRedisTemplate(RedisConnectionFactory connectionFactory, RedisSerializer redisSerializer) {
        this(redisSerializer);
        this.setConnectionFactory(connectionFactory);
        this.afterPropertiesSet();
    }

    /**
     * 预处理 Redis 连接，将原始连接包装为 {@link DefaultStringRedisConnection}。
     * <p>
     * 这确保了通过该模板执行的所有底层操作都使用字符串编解码，
     * 与 Key 的 String 序列化器保持一致。
     * </p>
     *
     * @param connection         原始 Redis 连接
     * @param existingConnection 是否为已有连接（true 表示从连接池获取的复用连接）
     * @return 包装后的 DefaultStringRedisConnection
     */
    protected RedisConnection preProcessConnection(RedisConnection connection, boolean existingConnection) {
        return new DefaultStringRedisConnection(connection);
    }
}
