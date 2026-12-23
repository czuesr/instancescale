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
 * Redis 命中后回填 Caffeine L1，二次 lookup 不再打 Redis。
 */
class FallbackCacheLookupTest {

    @Test
    void redisHitFillsL1() {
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
        verify(redis, times(1)).get("k");
    }

    @Test
    void l1HitSkipsRedis() {
        RedisCache redis = mock(RedisCache.class);
        RedisHealthChecker health = mock(RedisHealthChecker.class);
        when(health.isRedisHealthy()).thenReturn(true);
        com.github.benmanes.caffeine.cache.Cache<Object, Object> caffeine = Caffeine.newBuilder()
                .maximumSize(100)
                .build();
        caffeine.put("k", "local");

        FallbackCache cache = new FallbackCache("test", redis, caffeine, health);
        assertThat(cache.get("k").get()).isEqualTo("local");
        verify(redis, times(0)).get("k");
    }
}
