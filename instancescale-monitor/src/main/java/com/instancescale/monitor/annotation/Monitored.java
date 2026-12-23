package com.instancescale.monitor.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 方法级埋点注解：自动记录执行耗时（Timer）与成功/失败次数（Counter）。
 * <p>
 * 定位为业务代码的声明式埋点入口，替代手工 {@code record()}/{@code increment()} 调用。
 * 相比自研内存指标桶，直接写入 Micrometer {@code MeterRegistry}，Prometheus 可抓取、
 * 可告警、可看趋势，且天然支持百分位直方图。
 * </p>
 *
 * <p>使用示例：</p>
 * <pre>
 * {@literal @}Monitored("rag.upload", tags = {"docCategory=#{p0}", "env=prod"})
 * public ApiResult upload(DocUploadReqDTO req) { ... }
 * </pre>
 *
 * <p>tags 取值规则：{@code key=value}，value 为字面量；
 * 或以 {@code #{}} 包裹的 SpEL 表达式，变量为方法参数 {@code p0..pN} 与 {@code args}。</p>
 *
 * @author InstanceScale
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Monitored {

    /**
     * 指标名。为空时自动生成为类简单名.方法名。
     */
    String value() default "";

    /**
     * 指标标签，格式 "key=value" 或 "key=#{SpEL}"。
     * SpEL 变量：p0..pN（方法参数）、args（参数数组）。
     */
    String[] tags() default {};

    /**
     * 指标描述信息。
     */
    String description() default "";

    /**
     * 是否统计失败次数（异常时 counter 带 status=error）。
     */
    boolean countFailures() default true;
}