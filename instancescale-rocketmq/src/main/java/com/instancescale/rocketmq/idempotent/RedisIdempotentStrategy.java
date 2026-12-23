package com.instancescale.rocketmq.idempotent;

import com.instancescale.rocketmq.config.RocketMQProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.Collections;
import java.util.concurrent.TimeUnit;

/**
 * 基于 Redis 的幂等策略实现
 * <p>
 * 使用 Redis 的原子操作（Lua 脚本）实现分布式幂等锁。
 * 通过 SETNX + 过期时间保证锁的互斥性和自动释放。
 * </p>
 *
 * <p>Redis key 设计：
 * <pre>
 * key = keyPrefix + idempotentKey
 * value = STATUS_CONSUMING / STATUS_CONSUMED
 * ttl = 过期时间（秒）
 * </pre>
 * </p>
 *
 * <p>Lua 脚本保证原子性：
 * <ul>
 *   <li>TRY_MARK_SCRIPT: SETNX + EXPIRE（获取锁）</li>
 *   <li>MARK_CONSUMED_SCRIPT: CAS 更新状态（CONSUMING -> CONSUMED）</li>
 *   <li>MARK_FAILED_SCRIPT: CAS 删除锁（允许重试）</li>
 * </ul>
 * </p>
 */
@RequiredArgsConstructor
@Slf4j
public class RedisIdempotentStrategy implements IdempotentStrategy {

    private final StringRedisTemplate redisTemplate;
    private final String keyPrefix;

    /** 消费中状态 */
    private static final String STATUS_CONSUMING = "CONSUMING";
    /** 已消费状态 */
    private static final String STATUS_CONSUMED = "CONSUMED";

    /**
     * 尝试获取消费锁的 Lua 脚本
     * <p>逻辑：SETNX 加锁 -> 加锁成功设置过期时间 -> 返回结果</p>
     */
    private static final DefaultRedisScript<Long> TRY_MARK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('setnx', KEYS[1], ARGV[1]) == 0 then " +
                    "return 1; " +
                    "else " +
                    "redis.call('expire', KEYS[1], ARGV[2]); " +
                    "return 0; " +
                    "end",
            Long.class
    );

    /**
     * 标记已消费的 Lua 脚本
     * <p>逻辑：CAS 检查当前值为 CONSUMING -> 更新为 CONSUMED -> 设置过期时间</p>
     */
    private static final DefaultRedisScript<Long> MARK_CONSUMED_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then " +
                    "redis.call('set', KEYS[1], ARGV[2]); " +
                    "redis.call('expire', KEYS[1], ARGV[3]); " +
                    "return 1; " +
                    "else " +
                    "return 0; " +
                    "end",
            Long.class
    );

    /**
     * 标记失败（释放锁）的 Lua 脚本
     * <p>逻辑：CAS 检查当前值为 CONSUMING -> 删除 key（释放锁）</p>
     */
    private static final DefaultRedisScript<Long> MARK_FAILED_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then " +
                    "redis.call('del', KEYS[1]); " +
                    "return 1; " +
                    "else " +
                    "return 0; " +
                    "end",
            Long.class
    );

    public RedisIdempotentStrategy(StringRedisTemplate redisTemplate, RocketMQProperties properties) {
        this.redisTemplate = redisTemplate;
        this.keyPrefix = properties.getIdempotent().getKeyPrefix();
        log.info("[MQ-Idempotent] 初始化 Redis 幂等策略: keyPrefix={}", keyPrefix);
    }

    /**
     * 尝试标记消息为"消费中"（获取分布式锁）
     * <p>
     * 使用 Redis SETNX 原子操作，成功则设置过期时间。
     * 返回 1 表示锁已被持有（SETNX 返回 0），返回 0 表示获取成功。
     * </p>
     *
     * <p>Lua 脚本逻辑（TRY_MARK_SCRIPT）：
     * <pre>
     * if redis.call('setnx', KEYS[1], ARGV[1]) == 0 then
     *     return 1;  -- 锁已被持有，返回失败
     * else
     *     redis.call('expire', KEYS[1], ARGV[2]);  -- 设置过期时间（防死锁）
     *     return 0;  -- 获取成功
     * end
     * </pre>
     * </p>
     *
     * <p>注意事项：
     * <ul>
     *   <li>SETNX + EXPIRE 在同一个 Lua 脚本中执行，保证原子性</li>
     *   <li>consumingExpire 过期时间防止死锁（如消费者崩溃后锁未释放）</li>
     *   <li>Redis 异常时抛出异常，由消费端重试</li>
     * </ul>
     * </p>
     *
     * @param idempotentKey  幂等键
     * @param consumingExpire 消费中状态过期时间（秒）
     * @return true 表示获取成功，false 表示锁已被持有
     */
    @Override
    public boolean tryMarkConsuming(String idempotentKey, long consumingExpire) {
        String key = buildKey(idempotentKey);
        long startTime = System.currentTimeMillis();
        log.debug("[MQ-Idempotent] tryMarkConsuming 开始: idempotentKey={}, key={}, consumingExpire={}s",
                idempotentKey, key, consumingExpire);
        try {
            // ARGV[1]=CONSUMING, ARGV[2]=expire seconds；脚本 0=抢锁成功，1=锁已被占用
            Long result = redisTemplate.execute(
                    TRY_MARK_SCRIPT,
                    Collections.singletonList(key),
                    STATUS_CONSUMING,
                    String.valueOf(consumingExpire)
            );
            boolean success = result != null && result == 0L;
            long costMs = System.currentTimeMillis() - startTime;
            if (success) {
                log.debug("[MQ-Idempotent] tryMarkConsuming 成功: key={}, status=CONSUMING, expire={}s, costMs={}",
                        key, consumingExpire, costMs);
            } else {
                String currentValue = redisTemplate.opsForValue().get(key);
                log.debug("[MQ-Idempotent] tryMarkConsuming 失败(键已存在): key={}, currentStatus={}, costMs={}",
                        key, currentValue, costMs);
            }
            return success;
        } catch (Exception e) {
            long costMs = System.currentTimeMillis() - startTime;
            log.error("[MQ-Idempotent] tryMarkConsuming 异常: key=" + key + ", costMs=" + costMs + ", error=" + e, e);
            // Redis 故障时拒绝抢锁，让消费端重试，避免把消息当成已处理而丢掉
            throw new IllegalStateException("Redis idempotent lock unavailable", e);
        }
    }

    /**
     * 标记消息为"已消费"
     * <p>
     * 使用 CAS 操作将状态从 CONSUMING 更新为 CONSUMED。
     * 若 CAS 失败（状态已变更），则强写 CONSUMED 状态（兜底策略）。
     * </p>
     *
     * <p>Lua 脚本逻辑（MARK_CONSUMED_SCRIPT）：
     * <pre>
     * if redis.call('get', KEYS[1]) == ARGV[1] then  -- CAS 检查：当前值 == CONSUMING
     *     redis.call('set', KEYS[1], ARGV[2]);        -- 更新为 CONSUMED
     *     redis.call('expire', KEYS[1], ARGV[3]);     -- 设置过期时间
     *     return 1;  -- CAS 成功
     * else
     *     return 0;  -- CAS 失败（状态已变更）
     * end
     * </pre>
     * </p>
     *
     * <p>CAS 失败兜底：
     * 当 CAS 操作失败时（可能是其他线程已标记），使用强写确保状态最终为 CONSUMED。
     * 这是最终一致性的体现：宁可多写一次，也不允许状态不一致。
     * </p>
     *
     * @param idempotentKey  幂等键
     * @param expireSeconds   已消费状态过期时间（秒）
     */
    @Override
    public void markConsumed(String idempotentKey, long expireSeconds) {
        String key = buildKey(idempotentKey);
        long startTime = System.currentTimeMillis();
        log.debug("[MQ-Idempotent] markConsumed 开始: idempotentKey={}, key={}, expireSeconds={}s",
                idempotentKey, key, expireSeconds);
        try {
            Long result = redisTemplate.execute(
                    MARK_CONSUMED_SCRIPT,
                    Collections.singletonList(key),
                    STATUS_CONSUMING,
                    STATUS_CONSUMED,
                    String.valueOf(expireSeconds)
            );
            long costMs = System.currentTimeMillis() - startTime;
            if (result != null && result == 1L) {
                log.debug("[MQ-Idempotent] markConsumed 成功(CAS): key={}, status=CONSUMED, expire={}s, costMs={}",
                        key, expireSeconds, costMs);
            } else {
                redisTemplate.opsForValue().set(key, STATUS_CONSUMED, expireSeconds, TimeUnit.SECONDS);
                log.debug("[MQ-Idempotent] markConsumed 成功(强写): key={}, status=CONSUMED, expire={}s, costMs={}",
                        key, expireSeconds, costMs);
            }
        } catch (Exception e) {
            long costMs = System.currentTimeMillis() - startTime;
            log.error("[MQ-Idempotent] markConsumed 异常: key=" + key + ", costMs=" + costMs + ", error=" + e, e);
            throw new IllegalStateException("Redis idempotent mark consumed failed", e);
        }
    }

    /**
     * 标记消费失败（释放锁）
     * <p>
     * 使用 CAS 检查当前值为 CONSUMING 后删除 key。
     * 删除成功则允许消息重试消费。
     * </p>
     *
     * <p>Lua 脚本逻辑（MARK_FAILED_SCRIPT）：
     * <pre>
     * if redis.call('get', KEYS[1]) == ARGV[1] then  -- CAS 检查：当前值 == CONSUMING
     *     redis.call('del', KEYS[1]);                  -- 删除 key（释放锁）
     *     return 1;  -- 删除成功
     * else
     *     return 0;  -- 不存在或状态已变更
     * end
     * </pre>
     * </p>
     *
     * <p>释放锁后，下次消费时 tryMarkConsuming 可以重新获取锁，
     * 实现消息的重试消费。</p>
     *
     * @param idempotentKey 幂等键
     */
    @Override
    public void markFailed(String idempotentKey) {
        String key = buildKey(idempotentKey);
        long startTime = System.currentTimeMillis();
        log.debug("[MQ-Idempotent] markFailed 开始: idempotentKey={}, key={}", idempotentKey, key);
        try {
            Long result = redisTemplate.execute(
                    MARK_FAILED_SCRIPT,
                    Collections.singletonList(key),
                    STATUS_CONSUMING
            );
            boolean deleted = result != null && result == 1L;
            long costMs = System.currentTimeMillis() - startTime;
            if (deleted) {
                log.debug("[MQ-Idempotent] markFailed 成功: key={}, 已删除锁, costMs={}", key, costMs);
            } else {
                log.debug("[MQ-Idempotent] markFailed: key={}, 但不存在或状态已变更, costMs={}", key, costMs);
            }
        } catch (Exception e) {
            long costMs = System.currentTimeMillis() - startTime;
            log.error("[MQ-Idempotent] markFailed 异常: key=" + key + ", costMs=" + costMs + ", error=" + e, e);
            throw new IllegalStateException("Redis idempotent mark failed failed", e);
        }
    }

    /**
     * 查询消息是否已消费
     *
     * @param idempotentKey 幂等键
     * @return true 表示已消费
     */
    @Override
    public boolean isConsumed(String idempotentKey) {
        String key = buildKey(idempotentKey);
        long startTime = System.currentTimeMillis();
        try {
            String value = redisTemplate.opsForValue().get(key);
            boolean consumed = STATUS_CONSUMED.equals(value);
            long costMs = System.currentTimeMillis() - startTime;
            log.debug("[MQ-Idempotent] isConsumed: key={}, value={}, consumed={}, costMs={}",
                    key, value, consumed, costMs);
            return consumed;
        } catch (Exception e) {
            long costMs = System.currentTimeMillis() - startTime;
            log.error("[MQ-Idempotent] isConsumed 异常: key=" + key + ", costMs=" + costMs + ", error=" + e, e);
            throw new IllegalStateException("Redis idempotent lookup unavailable", e);
        }
    }

    /**
     * 构建 Redis key
     *
     * @param idempotentKey 幂等键
     * @return 完整的 Redis key
     */
    private String buildKey(String idempotentKey) {
        String key = keyPrefix + idempotentKey;
        log.trace("[MQ-Idempotent] buildKey: {} -> {}", idempotentKey, key);
        return key;
    }
}
