package com.instancescale.job.local;

import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LocalJobGuardTest {

    @Test
    void alwaysRunGuardExecutesOnEveryInstance() {
        AtomicBoolean ran = new AtomicBoolean();
        boolean executed = new AlwaysRunLocalJobGuard().runExclusive("job", () -> ran.set(true));
        assertThat(executed).isTrue();
        assertThat(ran).isTrue();
    }

    @Test
    void redissonGuardSkipsWhenLockIsHeldElsewhere() throws Exception {
        RedissonClient client = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        when(client.getLock("instancescale:job:lock:job")).thenReturn(lock);
        when(lock.tryLock(eq(0L), eq(TimeUnit.SECONDS))).thenReturn(false);

        AtomicBoolean ran = new AtomicBoolean();
        boolean executed = new RedissonLocalJobGuard(client).runExclusive("job", () -> ran.set(true));

        assertThat(executed).isFalse();
        assertThat(ran).isFalse();
        verify(lock, never()).unlock();
    }

    @Test
    void redissonGuardRunsAndUnlocksWhenLockAcquired() throws Exception {
        RedissonClient client = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        when(client.getLock("instancescale:job:lock:job")).thenReturn(lock);
        when(lock.tryLock(anyLong(), eq(TimeUnit.SECONDS))).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);

        AtomicBoolean ran = new AtomicBoolean();
        boolean executed = new RedissonLocalJobGuard(client).runExclusive("job", () -> ran.set(true));

        assertThat(executed).isTrue();
        assertThat(ran).isTrue();
        verify(lock).unlock();
    }
}
