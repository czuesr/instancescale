package com.instancescale.lock.aspect;

import com.instancescale.lock.annotation.PreventDuplication;
import com.instancescale.lock.config.CustomerEvaluator;
import com.instancescale.model.errorcode.BaseErrorCode;
import com.instancescale.model.exception.InstanceScaleException;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.expression.AnnotatedElementKey;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.annotation.Order;
import org.springframework.expression.EvaluationContext;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

/**
 * 防重复提交：持有锁 {@link PreventDuplication#expireSeconds()} 秒作为保护窗口，
 * <strong>成功路径不立即 unlock</strong>（避免方法刚返回就允许第二次提交）。
 * 业务失败时释放锁，允许立刻重试。
 */
@Aspect
@Order(10)
public class PreventDuplicationAspect {

    private static final Logger log = LoggerFactory.getLogger(PreventDuplicationAspect.class);

    private final String prefix;
    private final RedissonClient redissonClient;
    private final CustomerEvaluator<String> evaluator = new CustomerEvaluator<>();

    public PreventDuplicationAspect(String prefix, RedissonClient redissonClient) {
        this.prefix = prefix;
        this.redissonClient = redissonClient;
    }

    @Pointcut("@annotation(com.instancescale.lock.annotation.PreventDuplication)")
    public void pointCut() {
    }

    @Around("pointCut()")
    public Object doAround(ProceedingJoinPoint joinPoint) throws Throwable {
        MethodSignature methodSignature = (MethodSignature) joinPoint.getSignature();
        Method method = methodSignature.getMethod();
        PreventDuplication annotation = AnnotationUtils.findAnnotation(method, PreventDuplication.class);
        if (annotation == null) {
            return joinPoint.proceed();
        }

        String lockKey = getLockKey(joinPoint, annotation);
        RLock lock = redissonClient.getLock(lockKey);
        boolean locked = false;
        try {
            locked = lock.tryLock(
                    Math.max(0L, annotation.waitTimeMillis()),
                    Math.max(1L, annotation.expireSeconds()),
                    TimeUnit.SECONDS);
            if (!locked) {
                String msg = annotation.message() == null || annotation.message().isBlank()
                        ? BaseErrorCode.PREVENT_DUPLICATION.getErrorMsg()
                        : annotation.message();
                throw new InstanceScaleException(BaseErrorCode.PREVENT_DUPLICATION.getErrorCode(), msg);
            }
            return joinPoint.proceed();
        } catch (InstanceScaleException e) {
            // 防重拒绝本身保持窗口；其它业务失败释放锁，允许立刻重试
            if (locked && lock.isHeldByCurrentThread()
                    && !BaseErrorCode.PREVENT_DUPLICATION.getErrorCode().equals(e.getErrorCode())) {
                unlockQuietly(lock);
            }
            throw e;
        } catch (Exception e) {
            if (locked && lock.isHeldByCurrentThread()) {
                unlockQuietly(lock);
            }
            log.error(e.getMessage(), e);
            throw e;
        }
        // 成功：不 unlock，lease=expireSeconds 到期自动释放
    }

    private void unlockQuietly(RLock lock) {
        try {
            lock.unlock();
        } catch (Exception unlockEx) {
            log.warn("prevent-duplication unlock failed: {}", unlockEx.getMessage());
        }
    }

    private String getLockKey(ProceedingJoinPoint joinPoint, PreventDuplication preventDuplication) {
        String keyPrefix = this.prefix + joinPoint.getTarget().getClass().getName() + ":" + joinPoint.getSignature().getName();
        String dynamicValue = getValue(
                joinPoint.getTarget(),
                joinPoint.getArgs(),
                joinPoint.getTarget().getClass(),
                ((MethodSignature) joinPoint.getSignature()).getMethod(),
                preventDuplication.value());
        return keyPrefix + "::" + dynamicValue;
    }

    private String getValue(Object object, Object[] args, Class<?> clazz, Method method, String condition) {
        if (args == null) {
            return null;
        }
        EvaluationContext evaluationContext = this.evaluator.createEvaluationContext(object, clazz, method, args);
        AnnotatedElementKey methodKey = new AnnotatedElementKey(method, clazz);
        return this.evaluator.condition(condition, methodKey, evaluationContext, String.class);
    }
}
