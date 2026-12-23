package com.instancescale.ratelimit.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.concurrent.ConcurrentMap;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryRateLimiterTest {

    private final InMemoryRateLimiter limiter = new InMemoryRateLimiter();

    @AfterEach
    void tearDown() {
        limiter.shutdown();
    }

    @Test
    void allowsUpToLimitThenBlocks() {
        String key = "user:1";
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.tryAcquire(key, 5, 60)).as("第 %d 次应放行", i).isTrue();
        }
        assertThat(limiter.tryAcquire(key, 5, 60)).isFalse();
        assertThat(limiter.remaining(key, 5, 60)).isZero();
    }

    @Test
    void blocksAreIndependentPerKey() {
        assertThat(limiter.tryAcquire("a", 1, 60)).isTrue();
        assertThat(limiter.tryAcquire("a", 1, 60)).isFalse();
        assertThat(limiter.tryAcquire("b", 1, 60)).isTrue();
    }

    @Test
    void slidingWindowExpiresOldRecords() throws InterruptedException {
        String key = "sliding";
        assertThat(limiter.tryAcquire(key, 2, 1)).isTrue();

        Thread.sleep(1100);

        assertThat(limiter.remaining(key, 2, 1)).isEqualTo(2);
        assertThat(limiter.tryAcquire(key, 2, 1)).isTrue();
        assertThat(limiter.tryAcquire(key, 2, 1)).isTrue();
        assertThat(limiter.tryAcquire(key, 2, 1)).isFalse();
    }

    @Test
    void remainingReflectsUsage() {
        String key = "remaining";
        limiter.tryAcquire(key, 10, 60);
        limiter.tryAcquire(key, 10, 60);
        limiter.tryAcquire(key, 10, 60);
        assertThat(limiter.remaining(key, 10, 60)).isEqualTo(7);
    }

    @Test
    @SuppressWarnings("unchecked")
    void evictRemovesEmptyBuckets() throws Exception {
        String key = "evict-test";
        limiter.tryAcquire(key, 1, 1);
        Thread.sleep(1100);
        limiter.remaining(key, 1, 1);

        Field field = InMemoryRateLimiter.class.getDeclaredField("buckets");
        field.setAccessible(true);
        ConcurrentMap<String, ?> buckets = (ConcurrentMap<String, ?>) field.get(limiter);
        assertThat(buckets).containsKey(key);

        // Trigger evict manually via reflection
        java.lang.reflect.Method evictMethod = InMemoryRateLimiter.class.getDeclaredMethod("evict");
        evictMethod.setAccessible(true);
        evictMethod.invoke(limiter);

        assertThat(buckets).doesNotContainKey(key);
    }
}