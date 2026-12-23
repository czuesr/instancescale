package com.instancescale.cache.core;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.support.SimpleValueWrapper;
import org.springframework.data.redis.cache.RedisCache;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Redis 故障与 putIfAbsent 一致性：降级到 Caffeine，且 L1 不得覆盖 Redis 已有值。
 */
class FallbackCacheFailureTest {

    @Test
    void redisLookupFailureFallsBackToLocalLoader() {
        RedisCache redis = mock(RedisCache.class);
        when(redis.get(any(), any(java.util.concurrent.Callable.class)))
                .thenThrow(new IllegalStateException("redis-down"));
        RedisHealthChecker health = mock(RedisHealthChecker.class);
        when(health.isRedisHealthy()).thenReturn(true);

        FallbackCache cache = newCache(redis, health);
        String value = cache.get("k", () -> "from-db");

        assertThat(value).isEqualTo("from-db");
        verify(health).markUnhealthy();
        assertThat(cache.getCaffeineCache().getIfPresent("k")).isEqualTo("from-db");
    }

    @Test
    void redisUnhealthyServesL1WithoutTouchingRedis() {
        RedisCache redis = mock(RedisCache.class);
        RedisHealthChecker health = mock(RedisHealthChecker.class);
        when(health.isRedisHealthy()).thenReturn(false);
        FallbackCache cache = newCache(redis, health);
        cache.getCaffeineCache().put("k", "local");

        assertThat(cache.get("k").get()).isEqualTo("local");
        verify(redis, never()).get("k");
    }

    @Test
    void putIfAbsentDoesNotOverwriteRedisValueInL1() {
        RedisCache redis = mock(RedisCache.class);
        when(redis.putIfAbsent("k", "new")).thenReturn(new SimpleValueWrapper("old"));
        RedisHealthChecker health = mock(RedisHealthChecker.class);
        when(health.isRedisHealthy()).thenReturn(true);

        FallbackCache cache = newCache(redis, health);
        Cache.ValueWrapper existing = cache.putIfAbsent("k", "new");

        assertThat(existing.get()).isEqualTo("old");
        assertThat(cache.getCaffeineCache().getIfPresent("k")).isEqualTo("old");
    }

    @Test
    void putKeepsLocalValueWhenRedisWriteFails() {
        RedisCache redis = mock(RedisCache.class);
        org.mockito.Mockito.doThrow(new IllegalStateException("redis-down")).when(redis).put("k", "v");
        RedisHealthChecker health = mock(RedisHealthChecker.class);
        when(health.isRedisHealthy()).thenReturn(true);

        FallbackCache cache = newCache(redis, health);
        cache.put("k", "v");

        assertThat(cache.getCaffeineCache().getIfPresent("k")).isEqualTo("v");
        verify(health).markUnhealthy();
    }

    private static FallbackCache newCache(RedisCache redis, RedisHealthChecker health) {
        return new FallbackCache("test", redis, Caffeine.newBuilder()
                .maximumSize(100)
                .expireAfterWrite(Duration.ofMinutes(5))
                .build(), health);
    }
}
