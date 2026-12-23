package com.instancescale.common.redis.utils;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.concurrent.TimeUnit;

/**
 * 长整型（Long）Redis 工具类。
 * <p>
 * 基于 {@link StringRedisTemplate} 封装了 Long 类型的 Redis 操作，
 * 内部将 Long 值转换为字符串存储，读取时自动还原为 Long 类型。
 * 同时提供了原子自增、原子自减等数值操作方法。
 * </p>
 *
 * <h3>使用示例</h3>
 * <pre>{@code
 * @Autowired
 * private LongRedisUtil longRedisUtil;
 *
 * // 存储 Long 值
 * longRedisUtil.set("counter", 100L);
 *
 * // 原子自增
 * Long newValue = longRedisUtil.increment("counter"); // 返回 101
 *
 * // 按指定步长自增
 * longRedisUtil.incrementBy("counter", 10L); // 返回 111
 *
 * // 原子自减
 * longRedisUtil.decrement("counter"); // 返回 110
 * }</pre>
 *
 * @author InstanceScale
 */
@RequiredArgsConstructor
public class LongRedisUtil {

    /** 底层 Redis 操作模板，通过构造器注入 */
    private final StringRedisTemplate redisTemplate;

    /**
     * 设置 Long 类型的键值对（无过期时间）。
     * <p>内部将 Long 值通过 {@link String#valueOf} 转换为字符串存储。</p>
     *
     * @param key   Redis Key
     * @param value 要存储的 Long 值
     */
    public void set(String key, Long value) {
        redisTemplate.opsForValue().set(key, String.valueOf(value));
    }

    /**
     * 设置 Long 类型的键值对并指定过期时间。
     *
     * @param key     Redis Key
     * @param value   要存储的 Long 值
     * @param timeout 过期时长数值
     * @param unit    过期时间单位
     */
    public void set(String key, Long value, long timeout, TimeUnit unit) {
        redisTemplate.opsForValue().set(key, String.valueOf(value), timeout, unit);
    }

    /**
     * 根据 Key 获取 Long 类型的值。
     *
     * @param key Redis Key
     * @return 存储的 Long 值；如果 Key 不存在则返回 null
     */
    public Long get(String key) {
        String value = redisTemplate.opsForValue().get(key);
        return value == null ? null : Long.valueOf(value);
    }

    /**
     * 对指定 Key 的值进行原子自增操作（步长为1）。
     * <p>如果 Key 不存在，Redis 会先将其初始化为 0 再自增。</p>
     *
     * @param key Redis Key
     * @return 自增后的值
     */
    public Long increment(String key) {
        return redisTemplate.opsForValue().increment(key);
    }

    /**
     * 对指定 Key 的值进行原子自增操作（按指定步长）。
     *
     * @param key   Redis Key
     * @param delta 自增步长
     * @return 自增后的值
     */
    public Long incrementBy(String key, long delta) {
        return redisTemplate.opsForValue().increment(key, delta);
    }

    /**
     * 对指定 Key 的值进行原子自减操作（步长为1）。
     * <p>如果 Key 不存在，Redis 会先将其初始化为 0 再自减。</p>
     *
     * @param key Redis Key
     * @return 自减后的值
     */
    public Long decrement(String key) {
        return redisTemplate.opsForValue().decrement(key);
    }

    /**
     * 对指定 Key 的值进行原子自减操作（按指定步长）。
     *
     * @param key   Redis Key
     * @param delta 自减步长
     * @return 自减后的值
     */
    public Long decrementBy(String key, long delta) {
        return redisTemplate.opsForValue().increment(key, -delta);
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
