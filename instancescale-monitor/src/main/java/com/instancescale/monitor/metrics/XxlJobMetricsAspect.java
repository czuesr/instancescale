package com.instancescale.monitor.metrics;

import com.xxl.job.core.handler.annotation.XxlJob;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;

@Aspect
public class XxlJobMetricsAspect {

    /** Micrometer 指标注册中心 */
    private final MeterRegistry meterRegistry;
    /** 指标名前缀 */
    private final String prefix;

    /**
     * 构造函数。
     *
     * @param meterRegistry Micrometer 指标注册中心
     * @param prefix        指标名前缀
     */
    public XxlJobMetricsAspect(MeterRegistry meterRegistry, String prefix) {
        this.meterRegistry = meterRegistry;
        this.prefix = prefix;
    }

    /**
     * 环绕通知：拦截所有标注了 {@link XxlJob} 注解的定时任务方法，
     * 自动记录执行耗时（Timer）和执行次数（Counter，按成功/失败分类）。
     *
     * @param joinPoint AOP 连接点
     * @param xxlJob    XxlJob 注解实例，包含任务名称
     * @return 目标方法返回值
     * @throws Throwable 目标方法可能抛出的异常
     */
    @Around("@annotation(xxlJob)")
    public Object around(ProceedingJoinPoint joinPoint, XxlJob xxlJob) throws Throwable {
        String jobName = xxlJob.value();
        if (jobName == null || jobName.isBlank()) {
            MethodSignature signature = (MethodSignature) joinPoint.getSignature();
            jobName = signature.getMethod().getName();
        }
        Timer.Sample sample = Timer.start(meterRegistry);
        String status = "success";
        try {
            return joinPoint.proceed();
        } catch (Throwable ex) {
            status = "failure";
            throw ex;
        } finally {
            sample.stop(Timer.builder(prefix + ".xxljob.duration")
                    .tag("job", jobName)
                    .tag("status", status)
                    .description("XXL-Job execution duration")
                    .register(meterRegistry));
            Counter.builder(prefix + ".xxljob.executions")
                    .tag("job", jobName)
                    .tag("status", status)
                    .register(meterRegistry)
                    .increment();
        }
    }
}
