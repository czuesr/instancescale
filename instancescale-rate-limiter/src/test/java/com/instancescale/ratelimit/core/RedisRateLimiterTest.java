package com.instancescale.ratelimit.core;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Redis 固定窗口：计数判定与 Redis 故障时的 fail-open / fail-close。
 */
class RedisRateLimiterTest {

    @Test
    void allowsWhenCountWithinLimit() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), any())).thenReturn(3L);
        RedisRateLimiter limiter = new RedisRateLimiter(redis, "rl:", true);
        assertThat(limiter.tryAcquire("user", 5, 10)).isTrue();
    }

    @Test
    void blocksWhenCountExceedsLimit() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), any())).thenReturn(6L);
        RedisRateLimiter limiter = new RedisRateLimiter(redis, "rl:", true);
        assertThat(limiter.tryAcquire("user", 5, 10)).isFalse();
    }

    @Test
    void redisFailureFailOpenAllows() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), any()))
                .thenThrow(new IllegalStateException("redis-down"));
        RedisRateLimiter limiter = new RedisRateLimiter(redis, "rl:", true);
        assertThat(limiter.tryAcquire("user", 5, 10)).isTrue();
    }

    @Test
    void redisFailureFailCloseRejects() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), any()))
                .thenThrow(new IllegalStateException("redis-down"));
        RedisRateLimiter limiter = new RedisRateLimiter(redis, "rl:", false);
        assertThat(limiter.tryAcquire("user", 5, 10)).isFalse();
    }

    @Test
    void remainingUsesStoredCount() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), any())).thenReturn(2L);
        RedisRateLimiter limiter = new RedisRateLimiter(redis);
        assertThat(limiter.remaining("user", 5, 10)).isEqualTo(3);
    }
}
