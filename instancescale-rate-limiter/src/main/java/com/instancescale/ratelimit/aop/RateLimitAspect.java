package com.instancescale.ratelimit.aop;

import com.instancescale.ratelimit.annotation.RateLimit;
import com.instancescale.ratelimit.exception.RateLimitExceededException;
import com.instancescale.ratelimit.spi.RateLimiter;
import io.micrometer.core.instrument.MeterRegistry;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * {@link RateLimit} 注解切面：解析 SpEL key，再通过 {@link RateLimiter} 校验。
 * <p>
 * SpEL 表达式按字符串缓存 {@link Expression}，避免热路径每次 {@code parseExpression}（阿里规范：少重复解析）。
 * </p>
 *
 * @author InstanceScale
 */
@Aspect
public class RateLimitAspect {

    private final RateLimiter rateLimiter;
    private final MeterRegistry meterRegistry;
    private final SpelExpressionParser parser = new SpelExpressionParser();
    private final DefaultParameterNameDiscoverer parameterDiscoverer = new DefaultParameterNameDiscoverer();
    /** expression text → compiled SpEL；只增不删，表达式集合有界（注解常量） */
    private final ConcurrentMap<String, Expression> expressionCache = new ConcurrentHashMap<>();

    public RateLimitAspect(RateLimiter rateLimiter) {
        this(rateLimiter, null);
    }

    public RateLimitAspect(RateLimiter rateLimiter, MeterRegistry meterRegistry) {
        this.rateLimiter = rateLimiter;
        this.meterRegistry = meterRegistry;
    }

    @Around("@annotation(rateLimit)")
    public Object limit(ProceedingJoinPoint joinPoint, RateLimit rateLimit) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String key = resolveKey(rateLimit.key(), signature, joinPoint.getArgs());

        if (!rateLimiter.tryAcquire(key, rateLimit.limit(), rateLimit.windowSeconds())) {
            increment("instancescale.ratelimit.rejected");
            throw new RateLimitExceededException(key, rateLimit.windowSeconds(), rateLimit.message());
        }
        increment("instancescale.ratelimit.allowed");
        return joinPoint.proceed();
    }

    private void increment(String name) {
        if (meterRegistry != null) {
            meterRegistry.counter(name).increment();
        }
    }

    /**
     * 解析限流 key：纯字面量直接返回；含 {@code #}、{@code T(} 或 {@code +}（字符串拼接）时按 SpEL 求值。
     * <p>
     * {@code #} 覆盖参数引用（{@code #p0} / 参数名）。{@code T(} 与 {@code +} 覆盖
     * {@code "'video:publish:' + T(...UserContext).get().userNo"} 这类无 {@code #} 的表达式，
     * 否则所有用户会落入同一个桶。
     * </p>
     */
    private String resolveKey(String expression, MethodSignature signature, Object[] args) {
        if (expression == null || expression.isBlank()) {
            throw new IllegalArgumentException("@RateLimit.key 不能为空");
        }
        if (!needsSpel(expression)) {
            return expression;
        }
        Method method = signature.getMethod();
        EvaluationContext context = new StandardEvaluationContext();
        context.setVariable("args", args);
        String[] names = parameterDiscoverer.getParameterNames(method);
        for (int i = 0; i < args.length; i++) {
            context.setVariable("p" + i, args[i]);
            if (names != null && i < names.length) {
                context.setVariable(names[i], args[i]);
            }
        }
        Expression compiled = expressionCache.computeIfAbsent(expression, parser::parseExpression);
        String result = compiled.getValue(context, String.class);
        if (result == null || result.isBlank()) {
            throw new IllegalArgumentException(
                    "@RateLimit SpEL 表达式 '" + expression + "' 解析结果为空，请检查参数名或 #p0..#pN");
        }
        return result;
    }

    /** {@code #} 参数引用、{@code T(} 类型引用、或 {@code +} 字符串拼接都按 SpEL 求值。 */
    private static boolean needsSpel(String expression) {
        return expression.contains("#") || expression.contains("T(") || expression.contains("+");
    }
}
