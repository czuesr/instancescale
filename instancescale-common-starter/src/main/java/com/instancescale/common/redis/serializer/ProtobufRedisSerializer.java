package com.instancescale.common.redis.serializer;

import com.google.protobuf.Message;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.SerializationException;

import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * 基于 Protobuf 的 Redis 序列化器。
 * <p>
 * 支持将实现了 {@link com.google.protobuf.Message} 接口的 Protobuf 对象序列化为 byte 数组并存储到 Redis。
 * 序列化格式为：[4字节类名长度][类名UTF-8字节][Protobuf消息字节]。
 * </p>
 *
 * <h3>安全策略</h3>
 * <p>
 * 为了防止反序列化漏洞（如反序列化攻击），本序列化器内置了包名白名单机制：
 * 仅允许 {@code com.instancescale.} 开头的类进行序列化和反序列化操作，
 * 其他包名的类将抛出 {@link SerializationException}。
 * </p>
 *
 * <h3>使用场景</h3>
 * <ul>
 *   <li>当 {@code instancescale.redis.serializer=protobuf} 时，RedisConfig 会自动创建本实例</li>
 *   <li>适用于对序列化性能和数据体积有较高要求的场景</li>
 *   <li>要求存储的对象必须是 Protobuf 生成的 Message 子类</li>
 * </ul>
 *
 * @author InstanceScale
 * @see com.google.protobuf.Message
 */
public class ProtobufRedisSerializer implements RedisSerializer<Object> {

    /** 允许序列化的包名前缀白名单 */
    private static final Set<String> ALLOWED_PACKAGES = Set.of("com.instancescale.");

    /**
     * 检查给定类名是否在包名白名单中。
     *
     * @param className 完全限定类名
     * @return 如果类名以白名单中的任意前缀开头则返回 true，否则返回 false
     */
    private boolean isAllowed(String className) {
        return ALLOWED_PACKAGES.stream().anyMatch(className::startsWith);
    }

    /**
     * 将 Protobuf Message 对象序列化为 byte 数组。
     * <p>序列化格式：前4字节为类名长度（大端序），紧接着是类名的 UTF-8 字节，最后是 Protobuf 消息的二进制数据。</p>
     *
     * @param o 待序列化的对象，必须实现 {@link com.google.protobuf.Message} 接口
     * @return 序列化后的 byte 数组；如果对象为 null，返回空数组
     * @throws SerializationException 如果对象不是 Protobuf Message 类型，或类名不在白名单中
     */
    @Override
    public byte[] serialize(Object o) throws SerializationException {
        if (o == null) {
            return new byte[0];
        }
        if (!(o instanceof Message msg)) {
            throw new SerializationException("对象必须实现 com.google.protobuf.Message: " + o.getClass());
        }
        String className = o.getClass().getName();
        if (!isAllowed(className)) {
            throw new SerializationException("不允许序列化该类型: " + className);
        }
        // 获取 Protobuf 消息的二进制表示
        byte[] msgBytes = msg.toByteArray();
        // 获取类名的 UTF-8 编码字节
        byte[] classNameBytes = className.getBytes(StandardCharsets.UTF_8);
        // 分配结果数组：4字节长度前缀 + 类名字节 + 消息字节
        byte[] result = new byte[4 + classNameBytes.length + msgBytes.length];
        // 写入类名长度（大端序）
        result[0] = (byte) (classNameBytes.length >> 24);
        result[1] = (byte) (classNameBytes.length >> 16);
        result[2] = (byte) (classNameBytes.length >> 8);
        result[3] = (byte) classNameBytes.length;
        // 拷贝类名和消息数据到结果数组
        System.arraycopy(classNameBytes, 0, result, 4, classNameBytes.length);
        System.arraycopy(msgBytes, 0, result, 4 + classNameBytes.length, msgBytes.length);
        return result;
    }

    /**
     * 将 byte 数组反序列化为 Protobuf Message 对象。
     * <p>按照 serialize 方法的格式逆向解析：先读取类名长度，再读取类名，通过反射创建 Builder 并合并数据。</p>
     *
     * @param bytes 待反序列化的 byte 数组
     * @return 反序列化后的 Protobuf Message 对象；如果 byte 数组为 null 或空，返回 null
     * @throws SerializationException 如果类名不在白名单中，或反射调用失败，或 Protobuf 解析失败
     */
    @Override
    public Object deserialize(byte[] bytes) throws SerializationException {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        try {
            // 从大端序的前4字节中读取类名长度
            int classNameLen = ((bytes[0] & 0xFF) << 24) | ((bytes[1] & 0xFF) << 16)
                    | ((bytes[2] & 0xFF) << 8) | (bytes[3] & 0xFF);
            // 读取类名字符串
            String className = new String(bytes, 4, classNameLen, StandardCharsets.UTF_8);
            if (!isAllowed(className)) {
                throw new SerializationException("不允许反序列化该类型: " + className);
            }
            // 通过反射获取 Protobuf 的 Builder 并合并数据
            Class<?> clazz = Class.forName(className);
            Message.Builder builder = (Message.Builder) clazz.getMethod("newBuilder").invoke(null);
            builder.mergeFrom(bytes, 4 + classNameLen, bytes.length - 4 - classNameLen);
            return builder.build();
        } catch (SerializationException e) {
            throw e;
        } catch (Exception e) {
            throw new SerializationException("Protobuf反序列化失败", e);
        }
    }
}
