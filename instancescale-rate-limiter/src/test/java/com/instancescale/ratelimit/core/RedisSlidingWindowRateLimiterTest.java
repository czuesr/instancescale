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
 * Redis 滑动窗口：脚本返回值与故障降级。
 */
class RedisSlidingWindowRateLimiterTest {

    @Test
    void scriptOneMeansAllow() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), any(), any(), any(), any())).thenReturn(1L);
        RedisSlidingWindowRateLimiter limiter = new RedisSlidingWindowRateLimiter(redis, "sw:", true);
        assertThat(limiter.tryAcquire("k", 3, 1)).isTrue();
    }

    @Test
    void scriptZeroMeansReject() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), any(), any(), any(), any())).thenReturn(0L);
        RedisSlidingWindowRateLimiter limiter = new RedisSlidingWindowRateLimiter(redis, "sw:", true);
        assertThat(limiter.tryAcquire("k", 3, 1)).isFalse();
    }

    @Test
    void redisFailureHonorsFailOpen() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("redis-down"));
        assertThat(new RedisSlidingWindowRateLimiter(redis, "sw:", true).tryAcquire("k", 3, 1)).isTrue();
        assertThat(new RedisSlidingWindowRateLimiter(redis, "sw:", false).tryAcquire("k", 3, 1)).isFalse();
    }

    @Test
    void nullScriptResultHonorsFailOpen() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), any(), any(), any(), any())).thenReturn(null);
        assertThat(new RedisSlidingWindowRateLimiter(redis, "sw:", false).tryAcquire("k", 3, 1)).isFalse();
    }
}
