package com.instancescale.lock.aspect;

import com.instancescale.lock.annotation.DistributedLock;
import com.instancescale.model.exception.InstanceScaleException;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DistributedLockAspectTest {

    @Test
    void acquiresAndReleasesLock() throws Throwable {
        RedissonClient client = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        when(client.getLock(anyString())).thenReturn(lock);
        when(lock.tryLock(anyLong(), eq(TimeUnit.SECONDS))).thenReturn(true);
        when(lock.isLocked()).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);

        DistributedLockAspect aspect = new DistributedLockAspect("dl:", client);
        ProceedingJoinPoint pjp = joinPoint("order-1");
        when(pjp.proceed()).thenReturn("ok");

        assertThat(aspect.doAround(pjp)).isEqualTo("ok");
        verify(lock).unlock();
    }

    @Test
    void throwsWhenLockNotAcquired() throws Throwable {
        RedissonClient client = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        when(client.getLock(anyString())).thenReturn(lock);
        when(lock.tryLock(anyLong(), eq(TimeUnit.SECONDS))).thenReturn(false);

        DistributedLockAspect aspect = new DistributedLockAspect("dl:", client);
        ProceedingJoinPoint pjp = joinPoint("order-1");

        assertThatThrownBy(() -> aspect.doAround(pjp)).isInstanceOf(InstanceScaleException.class);
    }

    private ProceedingJoinPoint joinPoint(String id) throws Exception {
        Sample target = new Sample();
        Method method = Sample.class.getMethod("run", String.class);
        MethodSignature signature = mock(MethodSignature.class);
        when(signature.getMethod()).thenReturn(method);

        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);
        when(pjp.getSignature()).thenReturn(signature);
        when(pjp.getTarget()).thenReturn(target);
        when(pjp.getArgs()).thenReturn(new Object[]{id});
        return pjp;
    }

    static class Sample {
        @DistributedLock(key = "#id", waitTime = 1)
        public String run(String id) {
            return id;
        }
    }
}
