package com.instancescale.common.redis.utils;

import com.instancescale.common.redis.template.ObjectRedisTemplate;
import lombok.RequiredArgsConstructor;

import java.util.concurrent.TimeUnit;

/**
 * 通用对象类型 Redis 工具类。
 * <p>
 * 基于 {@link ObjectRedisTemplate} 封装了通用 Java 对象的 Redis 操作，
 * 支持任意类型的对象存储和读取。序列化策略由 {@link ObjectRedisTemplate} 所配置的
 * {@link org.springframework.data.redis.serializer.RedisSerializer} 决定。
 * </p>
 *
 * <h3>使用示例</h3>
 * <pre>{@code
 * @Autowired
 * private ObjectRedisUtil objectRedisUtil;
 *
 * // 存储任意对象
 * objectRedisUtil.set("user:1001", userDTO);
 *
 * // 存储并设置过期时间
 * objectRedisUtil.set("cache:product", productDTO, 10, TimeUnit.MINUTES);
 *
 * // 读取对象
 * UserDTO user = (UserDTO) objectRedisUtil.get("user:1001");
 * }</pre>
 *
 * @author InstanceScale
 * @see ObjectRedisTemplate
 */
@RequiredArgsConstructor
public class ObjectRedisUtil {

    /** 自定义的对象 Redis 操作模板，通过构造器注入 */
    private final ObjectRedisTemplate redisTemplate;

    /**
     * 设置对象类型的键值对（无过期时间）。
     *
     * @param key   Redis Key
     * @param value 要存储的 Java 对象
     */
    public void set(String key, Object value) {
        redisTemplate.opsForValue().set(key, value);
    }

    /**
     * 设置对象类型的键值对并指定过期时间。
     *
     * @param key     Redis Key
     * @param value   要存储的 Java 对象
     * @param timeout 过期时长数值
     * @param unit    过期时间单位
     */
    public void set(String key, Object value, long timeout, TimeUnit unit) {
        redisTemplate.opsForValue().set(key, value, timeout, unit);
    }

    /**
     * 根据 Key 获取存储的对象。
     *
     * @param key Redis Key
     * @return 存储的 Java 对象；如果 Key 不存在则返回 null
     */
    public Object get(String key) {
        return redisTemplate.opsForValue().get(key);
    }

    /**
     * 根据 Key 删除对应的键值对。
     *
     * @param key 要删除的 Redis Key
     * @return 如果删除成功返回 true，如果 Key 不存在返回 false
     */
    public Boolean delete(String key) {
        return redisTemplate.delete(key);
    }

    /**
     * 判断指定 Key 是否存在于 Redis 中。
     *
     * @param key 要检查的 Redis Key
     * @return 如果 Key 存在返回 true，否则返回 false
     */
    public Boolean hasKey(String key) {
        return redisTemplate.hasKey(key);
    }

    /**
     * 设置指定 Key 的过期时间。
     *
     * @param key     Redis Key
     * @param timeout 过期时长数值
     * @param unit    过期时间单位
     * @return 设置成功返回 true，Key 不存在返回 false
     */
    public Boolean expire(String key, long timeout, TimeUnit unit) {
        return redisTemplate.expire(key, timeout, unit);
    }

    /**
     * 获取指定 Key 的剩余过期时间。
     *
     * @param key  Redis Key
     * @param unit 返回结果的时间单位
     * @return 剩余过期时间；Key 不存在返回 -1，无过期时间返回 -2
     */
    public Long getExpire(String key, TimeUnit unit) {
        return redisTemplate.getExpire(key, unit);
    }
}
