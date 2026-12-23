package com.instancescale.ratelimit.core;

import com.instancescale.ratelimit.spi.RateLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.List;

/**
 * 基于 Redis 的<strong>固定窗口</strong>限流器（多实例共享计数）。
 * <p>
 * 算法：窗口内 {@code INCR}，首次命中时 {@code EXPIRE} 等于窗口秒数；超限返回 false。
 * 与 {@link InMemoryRateLimiter} 的滑动窗口不同，文档和配置说明不要混用。
 * </p>
 * <p>
 * Lua 脚本提升为 {@code static final}，避免每次 acquire 新建 {@link DefaultRedisScript}（阿里规范：热路径少分配）。
 * </p>
 *
 * @author InstanceScale
 */
public class RedisRateLimiter implements RateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimiter.class);

    private static final DefaultRedisScript<Long> INCR_SCRIPT = new DefaultRedisScript<>();
    private static final DefaultRedisScript<Long> GET_SCRIPT = new DefaultRedisScript<>();

    static {
        INCR_SCRIPT.setResultType(Long.class);
        INCR_SCRIPT.setScriptText(
                "local c = redis.call('INCR', KEYS[1]) "
                        + "if c == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end "
                        + "return c");
        GET_SCRIPT.setResultType(Long.class);
        GET_SCRIPT.setScriptText(
                "local c = redis.call('GET', KEYS[1]) "
                        + "if not c then return 0 else return tonumber(c) end");
    }

    private final StringRedisTemplate redisTemplate;
    private final String keyPrefix;
    /** Redis 异常时是否放行；与 {@code instancescale.ratelimit.fail-open} 对齐 */
    private final boolean failOpen;

    public RedisRateLimiter(StringRedisTemplate redisTemplate, String keyPrefix, boolean failOpen) {
        this.redisTemplate = redisTemplate;
        this.keyPrefix = keyPrefix;
        this.failOpen = failOpen;
    }

    public RedisRateLimiter(StringRedisTemplate redisTemplate, String keyPrefix) {
        this(redisTemplate, keyPrefix, true);
    }

    public RedisRateLimiter(StringRedisTemplate redisTemplate) {
        this(redisTemplate, "instancescale:ratelimit:", true);
    }

    /**
     * 尝试获取一次许可（固定窗口）。
     *
     * @param key           限流键
     * @param limit         窗口内最大允许次数
     * @param windowSeconds 固定窗口大小（秒）
     * @return true=放行，false=超限；Redis 异常时按 {@code failOpen} 决定放行或拒绝
     */
    @Override
    public boolean tryAcquire(String key, int limit, long windowSeconds) {
        Long count = exec(INCR_SCRIPT, key, windowSeconds);
        // Redis 故障时 exec 返回 null：fail-open 保可用，fail-close 保下游不被打满
        if (count == null) {
            return failOpen;
        }
        return count <= limit;
    }

    @Override
    public long remaining(String key, int limit, long windowSeconds) {
        Long count = exec(GET_SCRIPT, key, windowSeconds);
        long c = count == null ? 0 : count;
        return Math.max(0, limit - c);
    }

    private Long exec(DefaultRedisScript<Long> script, String key, long windowSeconds) {
        try {
            return redisTemplate.execute(script, List.of(keyPrefix + key), Long.toString(windowSeconds));
        } catch (Exception e) {
            log.warn("Redis rate limiter exec failed for key={}: {}", key, e.getMessage());
            return null;
        }
    }
}
