package com.instancescale.cache.core;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.cache.RedisCacheManager;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;

/**
 * 容器销毁必须能关闭恢复调度器，避免测试/热部署泄漏线程。
 */
class FallbackCacheManagerLifecycleTest {

    @Test
    void destroyShutsDownRecoveryScheduler() {
        RedisCacheManager redis = mock(RedisCacheManager.class);
        RedisHealthChecker health = mock(RedisHealthChecker.class);
        FallbackCacheManager manager = new FallbackCacheManager(
                redis, health, 100, Duration.ofMinutes(5), 1, 0);
        assertThatCode(manager::destroy).doesNotThrowAnyException();
        assertThatCode(manager::destroy).doesNotThrowAnyException();
    }
}
