package com.instancescale.cache.core;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.junit.jupiter.api.Test;
import org.springframework.cache.support.SimpleValueWrapper;
import org.springframework.data.redis.cache.RedisCache;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Redis 健康时读取以共享层为准，L1 只在 Redis 不可用时兜底。
 */
class FallbackCacheLookupTest {

    @Test
    void redisHitFillsL1AndStillConsultsRedis() {
        RedisCache redis = mock(RedisCache.class);
        when(redis.get("k")).thenReturn(new SimpleValueWrapper("v"));
        RedisHealthChecker health = mock(RedisHealthChecker.class);
        when(health.isRedisHealthy()).thenReturn(true);

        com.github.benmanes.caffeine.cache.Cache<Object, Object> caffeine = Caffeine.newBuilder()
                .maximumSize(100)
                .expireAfterWrite(Duration.ofMinutes(5))
                .build();

        FallbackCache cache = new FallbackCache("test", redis, caffeine, health);

        assertThat(cache.get("k").get()).isEqualTo("v");
        assertThat(caffeine.getIfPresent("k")).isEqualTo("v");
        assertThat(cache.get("k").get()).isEqualTo("v");
        verify(redis, times(2)).get("k");
    }

    @Test
    void healthyRedisIgnoresStaleL1() {
        RedisCache redis = mock(RedisCache.class);
        when(redis.get("k")).thenReturn(new SimpleValueWrapper("shared"));
        RedisHealthChecker health = mock(RedisHealthChecker.class);
        when(health.isRedisHealthy()).thenReturn(true);
        com.github.benmanes.caffeine.cache.Cache<Object, Object> caffeine = Caffeine.newBuilder()
                .maximumSize(100)
                .build();
        caffeine.put("k", "local");

        FallbackCache cache = new FallbackCache("test", redis, caffeine, health);
        assertThat(cache.get("k").get()).isEqualTo("shared");
        verify(redis, times(1)).get("k");
        assertThat(caffeine.getIfPresent("k")).isEqualTo("shared");
    }

    @Test
    void redisMissInvalidatesStaleL1() {
        RedisCache redis = mock(RedisCache.class);
        when(redis.get("k")).thenReturn(null);
        RedisHealthChecker health = mock(RedisHealthChecker.class);
        when(health.isRedisHealthy()).thenReturn(true);
        com.github.benmanes.caffeine.cache.Cache<Object, Object> caffeine = Caffeine.newBuilder()
                .maximumSize(100)
                .build();
        caffeine.put("k", "stale");

        FallbackCache cache = new FallbackCache("test", redis, caffeine, health);
        assertThat(cache.get("k")).isNull();
        assertThat(caffeine.getIfPresent("k")).isNull();
    }
}
