package com.instancescale.monitor.aspect;

import com.instancescale.monitor.annotation.Monitored;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.context.expression.MapAccessor;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 解析并执行 {@link Monitored} 注解的 AOP 切面。
 * <p>
 * 拦截所有标注了 {@link Monitored} 注解的方法，自动记录：
 * <ul>
 *   <li>执行耗时（通过 Timer 记录，支持百分位直方图）</li>
 *   <li>成功/失败次数（通过 Counter 记录，带 outcome=success/error 标签）</li>
 * </ul>
 * </p>
 * <p>
 * 成功路径：Counter 带 outcome=success 标签；异常路径：重新抛出且 Counter 带 outcome=error 标签。
 * 两种路径共用同一 Timer，便于 PromQL 按标签聚合成功率与耗时。
 * </p>
 *
 * @author InstanceScale
 */
@Aspect
public class MonitoredAspect {

    /** SpEL 表达式解析器，用于解析注解 tags 中的 SpEL 表达式 */
    private final SpelExpressionParser parser = new SpelExpressionParser();
    /** Micrometer 指标注册中心 */
    private final MeterRegistry registry;
    /** 指标名前缀 */
    private final String prefix;
    /** Timer 缓存键 = 指标名 + tags，避免首调用 tags 污染后续序列 */
    private final ConcurrentMap<String, Timer> timers = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Counter> counters = new ConcurrentHashMap<>();

    /**
     * 构造函数。
     *
     * @param registry Micrometer 指标注册中心
     * @param prefix   指标名前缀
     */
    public MonitoredAspect(MeterRegistry registry, String prefix) {
        this.registry = registry;
        this.prefix = prefix;
    }

    /**
     * 环绕通知：拦截标注了 @Monitored 的方法，记录 Timer 和 Counter。
     *
     * @param joinPoint AOP 连接点
     * @param annotation Monitored 注解实例
     * @return 目标方法返回值
     * @throws Throwable 目标方法可能抛出的异常
     */
    @Around("@annotation(annotation)")
    public Object around(ProceedingJoinPoint joinPoint, Monitored annotation) throws Throwable {
        Method method = resolveMethod(joinPoint);
        String metricName = resolveName(annotation, method);
        Tags tags = resolveTags(annotation, joinPoint.getArgs());
        String timerKey = metricName + "|" + tags;
        Timer timer = timers.computeIfAbsent(timerKey, k -> Timer.builder(prefix + "." + metricName)
                .description(annotation.description())
                .tags(tags)
                .publishPercentileHistogram()
                .register(registry));

        long start = System.nanoTime();
        try {
            Object result = joinPoint.proceed();
            timer.record(Duration.ofNanos(System.nanoTime() - start));
            if (annotation.countFailures()) {
                callCounter(metricName, tags, "success").increment();
            }
            return result;
        } catch (Throwable t) {
            timer.record(Duration.ofNanos(System.nanoTime() - start));
            if (annotation.countFailures()) {
                callCounter(metricName, tags, "error").increment();
            }
            throw t;
        }
    }

    private Counter callCounter(String metricName, Tags tags, String outcome) {
        String key = metricName + "|outcome=" + outcome + "|" + tags;
        return counters.computeIfAbsent(key, k -> Counter.builder(prefix + "." + metricName + ".calls")
                .tags(Tags.concat(tags, "outcome", outcome))
                .register(registry));
    }

    /**
     * 解析指标名称：优先使用注解 value，否则自动生成为 类简单名.方法名。
     *
     * @param annotation Monitored 注解实例
     * @param method     目标方法
     * @return 指标名称
     */
    private String resolveName(Monitored annotation, Method method) {
        if (annotation.value() != null && !annotation.value().isBlank()) {
            return annotation.value();
        }
        if (method == null) {
            return "annotated.method";
        }
        return method.getDeclaringClass().getSimpleName() + "." + method.getName();
    }

    /**
     * 解析注解中的 tags，支持字面量和 SpEL 表达式两种形式。
     *
     * @param annotation Monitored 注解实例
     * @param args       方法参数数组
     * @return 解析后的 Tags 对象
     */
    private Tags resolveTags(Monitored annotation, Object[] args) {
        if (annotation.tags() == null || annotation.tags().length == 0) {
            return Tags.empty();
        }
        List<Tag> result = new ArrayList<>(annotation.tags().length);
        StandardEvaluationContext context = new StandardEvaluationContext();
        context.addPropertyAccessor(new MapAccessor());
        Map<String, Object> root = new java.util.HashMap<>();
        root.put("args", args);
        for (int i = 0; i < args.length; i++) {
            root.put("p" + i, args[i]);
            context.setVariable("p" + i, args[i]);
        }
        context.setVariable("args", args);
        context.setRootObject(root);
        for (String item : annotation.tags()) {
            int idx = item.indexOf('=');
            if (idx <= 0) {
                continue;
            }
            String key = item.substring(0, idx).trim();
            String rawValue = item.substring(idx + 1).trim();
            String value;
            if (rawValue.startsWith("#{") && rawValue.endsWith("}")) {
                String expression = rawValue.substring(2, rawValue.length() - 1);
                Object evaluated = parser.parseExpression(expression).getValue(context);
                value = String.valueOf(evaluated);
            } else {
                value = rawValue;
            }
            result.add(Tag.of(key, value));
        }
        return Tags.of(result);
    }

    /**
     * 从 AOP 连接点中解析目标方法。
     *
     * @param joinPoint AOP 连接点
     * @return 目标方法，无法解析时返回 null
     */
    private Method resolveMethod(ProceedingJoinPoint joinPoint) {
        Object signature = joinPoint.getSignature();
        if (signature instanceof MethodSignature methodSignature) {
            return methodSignature.getMethod();
        }
        return null;
    }
}