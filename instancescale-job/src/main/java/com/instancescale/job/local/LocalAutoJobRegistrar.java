package com.instancescale.job.local;

import com.instancescale.job.annotation.AutoJob;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.util.ReflectionUtils;
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 扫描 {@link AutoJob}，用本地 {@link TaskScheduler} + Cron 调度（无需 XXL 调度中心）。
 * 多实例且存在 Redisson 时，通过 {@link LocalJobGuard} 保证同一任务只在一个副本执行。
 * <p>
 * 在全部单例初始化完成后再扫描，避免作为 BeanPostProcessor 过早创建依赖、触发启动告警。
 * </p>
 */
public class LocalAutoJobRegistrar implements SmartInitializingSingleton, ApplicationContextAware {

    private static final Logger log = LoggerFactory.getLogger(LocalAutoJobRegistrar.class);

    private final TaskScheduler scheduler;
    private final LocalJobGuard jobGuard;
    private final MeterRegistry meterRegistry;
    private final Map<String, Boolean> registered = new ConcurrentHashMap<>();
    private final AtomicInteger seq = new AtomicInteger();
    private ApplicationContext applicationContext;

    public LocalAutoJobRegistrar(TaskScheduler scheduler) {
        this(scheduler, new AlwaysRunLocalJobGuard(), null);
    }

    public LocalAutoJobRegistrar(TaskScheduler scheduler, LocalJobGuard jobGuard, MeterRegistry meterRegistry) {
        this.scheduler = scheduler;
        this.jobGuard = jobGuard == null ? new AlwaysRunLocalJobGuard() : jobGuard;
        this.meterRegistry = meterRegistry;
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (applicationContext == null) {
            return;
        }
        String[] names = applicationContext.getBeanNamesForType(Object.class, false, false);
        for (String beanName : names) {
            registerBean(applicationContext.getBean(beanName), beanName);
        }
    }

    /**
     * 扫描单个 Bean 上的 {@link AutoJob} 并注册调度。测试可直接调用。
     */
    public void registerBean(Object bean, String beanName) {
        if (bean == null) {
            return;
        }
        Class<?> targetClass = AopUtils.getTargetClass(bean);
        Map<Method, AutoJob> methods = MethodIntrospector.selectMethods(targetClass,
                (MethodIntrospector.MetadataLookup<AutoJob>) method ->
                        AnnotatedElementUtils.findMergedAnnotation(method, AutoJob.class));
        methods.forEach((method, autoJob) -> register(bean, method, autoJob));
    }

    private void register(Object bean, Method method, AutoJob autoJob) {
        if (!StringUtils.hasText(autoJob.cron())) {
            throw new IllegalStateException("@AutoJob on " + method + " requires cron");
        }
        String handler = StringUtils.hasText(autoJob.jobHandler())
                ? autoJob.jobHandler()
                : bean.getClass().getSimpleName() + "#" + method.getName() + "-" + seq.incrementAndGet();
        if (registered.putIfAbsent(handler, Boolean.TRUE) != null) {
            log.warn("[LocalAutoJob] duplicate handler skipped: {}", handler);
            return;
        }
        Method invocable = AopUtils.selectInvocableMethod(method, bean.getClass());
        ReflectionUtils.makeAccessible(invocable);
        scheduler.schedule(() -> run(handler, bean, invocable), new CronTrigger(autoJob.cron()));
        log.info("[LocalAutoJob] registered handler={} cron={} desc={}",
                handler, autoJob.cron(), autoJob.jobDesc());
    }

    private void run(String handler, Object bean, Method invocable) {
        long start = System.nanoTime();
        boolean executed = jobGuard.runExclusive(handler, () -> {
            try {
                invocable.invoke(bean);
                record(handler, "success", start);
                log.debug("[LocalAutoJob] {} ok {}ms", handler, (System.nanoTime() - start) / 1_000_000);
            } catch (Exception e) {
                record(handler, "failure", start);
                log.error("[LocalAutoJob] {} failed: {}", handler, e.getMessage(), e);
            }
        });
        if (!executed) {
            record(handler, "skipped", start);
        }
    }

    private void record(String handler, String status, long startNanos) {
        if (meterRegistry == null) {
            return;
        }
        meterRegistry.counter("instancescale.job.executions", "handler", handler, "status", status).increment();
        meterRegistry.timer("instancescale.job.duration", "handler", handler, "status", status)
                .record(java.time.Duration.ofNanos(System.nanoTime() - startNanos));
    }
}
