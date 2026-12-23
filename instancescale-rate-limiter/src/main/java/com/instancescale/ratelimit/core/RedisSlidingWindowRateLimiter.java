package com.instancescale.ratelimit.core;

import com.instancescale.ratelimit.spi.RateLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.List;
import java.util.UUID;

/**
 * Redis <strong>滑动窗口</strong>限流：ZSET 存时间戳成员，窗口外 ZREMRANGEBYSCORE，计数超限拒绝。
 * <p>比固定窗口更平滑，适合点赞/评论/发布等多实例热路径。</p>
 */
public class RedisSlidingWindowRateLimiter implements RateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisSlidingWindowRateLimiter.class);

    private static final DefaultRedisScript<Long> SLIDING = new DefaultRedisScript<>();
    private static final DefaultRedisScript<Long> COUNT = new DefaultRedisScript<>();

    static {
        SLIDING.setResultType(Long.class);
        // ARGV[1]=nowMs ARGV[2]=windowMs ARGV[3]=limit ARGV[4]=member
        // return 1=放行 0=拒绝
        SLIDING.setScriptText(
                "local key = KEYS[1]\n"
                        + "local now = tonumber(ARGV[1])\n"
                        + "local window = tonumber(ARGV[2])\n"
                        + "local limit = tonumber(ARGV[3])\n"
                        + "local member = ARGV[4]\n"
                        + "redis.call('ZREMRANGEBYSCORE', key, 0, now - window)\n"
                        + "local c = redis.call('ZCARD', key)\n"
                        + "if c >= limit then return 0 end\n"
                        + "redis.call('ZADD', key, now, member)\n"
                        + "redis.call('PEXPIRE', key, window)\n"
                        + "return 1\n");
        COUNT.setResultType(Long.class);
        COUNT.setScriptText(
                "local key = KEYS[1]\n"
                        + "local now = tonumber(ARGV[1])\n"
                        + "local window = tonumber(ARGV[2])\n"
                        + "redis.call('ZREMRANGEBYSCORE', key, 0, now - window)\n"
                        + "return redis.call('ZCARD', key)\n");
    }

    private final StringRedisTemplate redisTemplate;
    private final String keyPrefix;
    private final boolean failOpen;

    public RedisSlidingWindowRateLimiter(StringRedisTemplate redisTemplate, String keyPrefix, boolean failOpen) {
        this.redisTemplate = redisTemplate;
        this.keyPrefix = keyPrefix;
        this.failOpen = failOpen;
    }

    public RedisSlidingWindowRateLimiter(StringRedisTemplate redisTemplate) {
        this(redisTemplate, "instancescale:ratelimit:sw:", true);
    }

    @Override
    public boolean tryAcquire(String key, int limit, long windowSeconds) {
        long now = System.currentTimeMillis();
        long windowMs = Math.max(1L, windowSeconds) * 1000L;
        String member = now + "-" + UUID.randomUUID();
        try {
            Long ok = redisTemplate.execute(
                    SLIDING,
                    List.of(keyPrefix + key),
                    Long.toString(now),
                    Long.toString(windowMs),
                    Integer.toString(limit),
                    member);
            if (ok == null) {
                return failOpen;
            }
            return ok == 1L;
        } catch (Exception e) {
            log.warn("Redis sliding limiter failed key={}: {}", key, e.getMessage());
            return failOpen;
        }
    }

    @Override
    public long remaining(String key, int limit, long windowSeconds) {
        long now = System.currentTimeMillis();
        long windowMs = Math.max(1L, windowSeconds) * 1000L;
        try {
            Long count = redisTemplate.execute(
                    COUNT,
                    List.of(keyPrefix + key),
                    Long.toString(now),
                    Long.toString(windowMs));
            long c = count == null ? 0 : count;
            return Math.max(0, limit - c);
        } catch (Exception e) {
            log.warn("Redis sliding remaining failed key={}: {}", key, e.getMessage());
            return limit;
        }
    }
}
