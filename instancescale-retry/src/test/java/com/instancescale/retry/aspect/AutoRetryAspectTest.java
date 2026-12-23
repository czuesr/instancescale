package com.instancescale.retry.aspect;

import com.instancescale.retry.annotation.AutoRetry;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AutoRetry} 失败路径：重试成功、耗尽后抛出、降级方法、非目标异常不重试。
 */
class AutoRetryAspectTest {

    private final AutoRetryAspect aspect = new AutoRetryAspect();

    @Test
    void retriesUntilSuccess() throws Throwable {
        FlakyService target = new FlakyService();
        ProceedingJoinPoint pjp = joinPoint(target, "retryUntilOk");
        when(pjp.proceed()).thenAnswer(invocation -> target.retryUntilOk());

        Object result = aspect.around(pjp, annotation(FlakyService.class, "retryUntilOk"));

        assertThat(result).isEqualTo("ok");
        verify(pjp, times(3)).proceed();
    }

    @Test
    void exhaustsAttemptsAndRethrows() throws Throwable {
        AlwaysFail target = new AlwaysFail();
        ProceedingJoinPoint pjp = joinPoint(target, "alwaysFail");
        when(pjp.proceed()).thenAnswer(invocation -> target.alwaysFail());

        assertThatThrownBy(() -> aspect.around(pjp, annotation(AlwaysFail.class, "alwaysFail")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("still-down");
        verify(pjp, times(3)).proceed();
    }

    @Test
    void fallbackInvokedAfterExhaustion() throws Throwable {
        FallbackService target = new FallbackService();
        ProceedingJoinPoint pjp = joinPoint(target, "callRemote");
        when(pjp.proceed()).thenAnswer(invocation -> target.callRemote());
        when(pjp.getArgs()).thenReturn(new Object[0]);

        Object result = aspect.around(pjp, annotation(FallbackService.class, "callRemote"));

        assertThat(result).isEqualTo("degraded");
        verify(pjp, times(2)).proceed();
    }

    @Test
    void nonRetryableExceptionIsNotRetried() throws Throwable {
        SelectiveService target = new SelectiveService();
        ProceedingJoinPoint pjp = joinPoint(target, "onlyIo");
        when(pjp.proceed()).thenThrow(new IllegalArgumentException("bad-arg"));

        assertThatThrownBy(() -> aspect.around(pjp, annotation(SelectiveService.class, "onlyIo")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("bad-arg");
        verify(pjp, times(1)).proceed();
    }

    private static AutoRetry annotation(Class<?> type, String method) throws Exception {
        return type.getMethod(method).getAnnotation(AutoRetry.class);
    }

    private static ProceedingJoinPoint joinPoint(Object target, String methodName) throws Exception {
        Method method = target.getClass().getMethod(methodName);
        MethodSignature signature = mock(MethodSignature.class);
        when(signature.getMethod()).thenReturn(method);
        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);
        when(pjp.getSignature()).thenReturn(signature);
        when(pjp.getTarget()).thenReturn(target);
        when(pjp.getArgs()).thenReturn(new Object[0]);
        return pjp;
    }

    static class FlakyService {
        private final AtomicInteger calls = new AtomicInteger();

        @AutoRetry(maxAttempts = 3, backoff = 1, multiplier = 1.0, jitter = false)
        public String retryUntilOk() {
            if (calls.incrementAndGet() < 3) {
                throw new IllegalStateException("transient");
            }
            return "ok";
        }
    }

    static class AlwaysFail {
        @AutoRetry(maxAttempts = 3, backoff = 1, multiplier = 1.0, jitter = false)
        public String alwaysFail() {
            throw new IllegalStateException("still-down");
        }
    }

    static class FallbackService {
        @AutoRetry(maxAttempts = 2, backoff = 1, multiplier = 1.0, jitter = false, fallback = "degrade")
        public String callRemote() {
            throw new IllegalStateException("remote-down");
        }

        public String degrade() {
            return "degraded";
        }
    }

    static class SelectiveService {
        @AutoRetry(maxAttempts = 3, backoff = 1, multiplier = 1.0, jitter = false, retryFor = java.io.IOException.class)
        public String onlyIo() {
            throw new IllegalArgumentException("bad-arg");
        }
    }
}
