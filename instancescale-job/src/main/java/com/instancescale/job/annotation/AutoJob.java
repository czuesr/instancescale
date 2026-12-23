package com.instancescale.job.annotation;

import java.lang.annotation.*;

/**
 * 自动任务注解。
 * <p>
 * 默认由本地 Cron 调度（{@code instancescale.job.mode=local}）注册到进程内 {@code TaskScheduler}。
 * 存在 Redisson 时，多实例下同一 {@code jobHandler} 互斥执行。
 * 当 {@code instancescale.job.mode=xxl} 时，也可配合 XXL-JOB 调度中心使用。
 * </p>
 *
 * <p>使用示例:</p>
 * <pre>
 * &#64;AutoJob(jobHandler = "orderTimeoutCheck", cron = "0 0/5 * * * ?", jobDesc = "订单超时检查")
 * public void checkOrderTimeout() { ... }
 * </pre>
 *
 * @author InstanceScale
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AutoJob {

    /**
     * 任务处理器名称，全局唯一；为空时按类名#方法名生成。
     *
     * @return 任务处理器名称
     */
    String jobHandler() default "";

    /**
     * Cron 表达式（本地模式必填）。
     *
     * @return Cron 表达式
     */
    String cron() default "";

    /**
     * 任务描述。
     *
     * @return 任务描述
     */
    String jobDesc() default "";
}
