package com.instancescale.rocketmq.idempotent;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Redis 幂等锁：脚本返回 0 才算抢锁成功；ARGV 必须是 CONSUMING + 过期秒数。
 */
class RedisIdempotentStrategyTest {

    @Test
    @SuppressWarnings("unchecked")
    void firstAcquireSucceedsWhenScriptReturnsZero() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), eq("CONSUMING"), eq("300"))).thenReturn(0L);

        RedisIdempotentStrategy strategy = new RedisIdempotentStrategy(redis, "mq:idempotent:");
        assertThat(strategy.tryMarkConsuming("msg-1", 300)).isTrue();
    }

    @Test
    @SuppressWarnings("unchecked")
    void acquireFailsWhenKeyAlreadyHeld() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.execute(any(RedisScript.class), anyList(), eq("CONSUMING"), eq("300"))).thenReturn(1L);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get("mq:idempotent:msg-1")).thenReturn("CONSUMING");

        RedisIdempotentStrategy strategy = new RedisIdempotentStrategy(redis, "mq:idempotent:");
        assertThat(strategy.tryMarkConsuming("msg-1", 300)).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void redisFailureFailsClosed() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), eq("CONSUMING"), eq("300")))
                .thenThrow(new IllegalStateException("redis down"));

        RedisIdempotentStrategy strategy = new RedisIdempotentStrategy(redis, "mq:idempotent:");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> strategy.tryMarkConsuming("msg-1", 300))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Redis idempotent lock unavailable");
    }
}
