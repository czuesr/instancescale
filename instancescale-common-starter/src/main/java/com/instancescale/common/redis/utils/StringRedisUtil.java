package com.instancescale.common.redis.utils;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.concurrent.TimeUnit;

/**
 * 字符串类型 Redis 工具类。
 * <p>
 * 基于 {@link StringRedisTemplate} 封装了常用的 String 类型 Redis 操作，
 * 包括 set、get、删除、判断 Key 是否存在、设置过期时间、获取剩余过期时间等。
 * 所有方法均为线程安全的。
 * </p>
 *
 * <h3>使用示例</h3>
 * <pre>{@code
 * // 注入使用
 * @Autowired
 * private StringRedisUtil stringRedisUtil;
 *
 * // 存储键值对
 * stringRedisUtil.set("name", "张三");
 *
 * // 存储并设置过期时间
 * stringRedisUtil.set("token", "abc123", 30, TimeUnit.MINUTES);
 *
 * // 获取值
 * String name = stringRedisUtil.get("name");
 *
 * // 删除键
 * stringRedisUtil.delete("name");
 * }</pre>
 *
 * @author InstanceScale
 */
@RequiredArgsConstructor
public class StringRedisUtil {

    /** 底层 Redis 操作模板，通过构造器注入 */
    private final StringRedisTemplate redisTemplate;

    /**
     * 设置键值对（无过期时间）。
     *
     * @param key   Redis Key
     * @param value 要存储的字符串值
     */
    public void set(String key, String value) {
        redisTemplate.opsForValue().set(key, value);
    }

    /**
     * 设置键值对并指定过期时间。
     *
     * @param key     Redis Key
     * @param value   要存储的字符串值
     * @param timeout 过期时长数值
     * @param unit    过期时间单位（如 {@link TimeUnit#SECONDS}、{@link TimeUnit#MINUTES}）
     */
    public void set(String key, String value, long timeout, TimeUnit unit) {
        redisTemplate.opsForValue().set(key, value, timeout, unit);
    }

    /**
     * 根据 Key 获取对应的字符串值。
     *
     * @param key Redis Key
     * @return 存储的字符串值；如果 Key 不存在则返回 null
     */
    public String get(String key) {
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
     * @return 剩余过期时间（以指定单位表示）；如果 Key 不存在返回 -1，如果 Key 没有设置过期时间返回 -2
     */
    public Long getExpire(String key, TimeUnit unit) {
        return redisTemplate.getExpire(key, unit);
    }
}
