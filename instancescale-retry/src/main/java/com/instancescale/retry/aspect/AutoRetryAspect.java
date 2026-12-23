package com.instancescale.retry.aspect;

import com.instancescale.retry.annotation.AutoRetry;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.retry.backoff.ExponentialRandomBackOffPolicy;
import org.springframework.retry.backoff.FixedBackOffPolicy;
import org.springframework.retry.policy.SimpleRetryPolicy;
import org.springframework.retry.support.RetryTemplate;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * {@link AutoRetry} 切面：缓存 RetryTemplate，支持指数退避 + 抖动。
 */
@Aspect
public class AutoRetryAspect {

    private final ConcurrentMap<String, RetryTemplate> templates = new ConcurrentHashMap<>();

    @Around("@annotation(autoRetry)")
    public Object around(ProceedingJoinPoint point, AutoRetry autoRetry) throws Throwable {
        RetryTemplate retryTemplate = templates.computeIfAbsent(cacheKey(autoRetry), k -> build(autoRetry));
        try {
            return retryTemplate.execute(
                    context -> point.proceed(),
                    context -> {
                        Throwable last = context.getLastThrowable();
                        if (autoRetry.fallback().isEmpty()) {
                            if (last instanceof Exception ex) {
                                throw ex;
                            }
                            if (last instanceof Error err) {
                                throw err;
                            }
                            throw new IllegalStateException(last);
                        }
                        Method method = ((MethodSignature) point.getSignature()).getMethod();
                        Method fallbackMethod = findFallbackMethod(
                                point.getTarget().getClass(), autoRetry.fallback(), method.getParameterTypes());
                        if (fallbackMethod == null) {
                            if (last instanceof Exception ex) {
                                throw ex;
                            }
                            throw new IllegalStateException(last);
                        }
                        fallbackMethod.setAccessible(true);
                        return fallbackMethod.invoke(point.getTarget(), point.getArgs());
                    });
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            if (cause instanceof Exception ex) {
                throw ex;
            }
            throw cause;
        }
    }

    private static String cacheKey(AutoRetry a) {
        StringBuilder sb = new StringBuilder();
        sb.append(a.maxAttempts()).append('|')
                .append(a.backoff()).append('|')
                .append(a.multiplier()).append('|')
                .append(a.maxBackoff()).append('|')
                .append(a.jitter()).append('|');
        for (Class<? extends Throwable> c : a.retryFor()) {
            sb.append(c.getName()).append(',');
        }
        return sb.toString();
    }

    private static RetryTemplate build(AutoRetry autoRetry) {
        RetryTemplate retryTemplate = new RetryTemplate();
        if (autoRetry.multiplier() > 1.0d || autoRetry.jitter()) {
            ExponentialRandomBackOffPolicy policy = new ExponentialRandomBackOffPolicy();
            policy.setInitialInterval(Math.max(1L, autoRetry.backoff()));
            policy.setMultiplier(Math.max(1.0d, autoRetry.multiplier()));
            policy.setMaxInterval(Math.max(autoRetry.backoff(), autoRetry.maxBackoff()));
            retryTemplate.setBackOffPolicy(policy);
        } else {
            FixedBackOffPolicy fixed = new FixedBackOffPolicy();
            fixed.setBackOffPeriod(Math.max(0L, autoRetry.backoff()));
            retryTemplate.setBackOffPolicy(fixed);
        }
        Map<Class<? extends Throwable>, Boolean> retryable = new HashMap<>();
        for (Class<? extends Throwable> exClass : autoRetry.retryFor()) {
            retryable.put(exClass, true);
        }
        retryTemplate.setRetryPolicy(new SimpleRetryPolicy(autoRetry.maxAttempts(), retryable));
        return retryTemplate;
    }

    private Method findFallbackMethod(Class<?> clazz, String methodName, Class<?>[] parameterTypes) {
        Class<?> current = clazz;
        while (current != null && current != Object.class) {
            try {
                return current.getDeclaredMethod(methodName, parameterTypes);
            } catch (NoSuchMethodException e) {
                current = current.getSuperclass();
            }
        }
        return null;
    }
}
