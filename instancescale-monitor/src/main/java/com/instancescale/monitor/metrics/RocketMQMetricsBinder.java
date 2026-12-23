package com.instancescale.monitor.metrics;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.context.ApplicationContext;

import java.util.Map;

/**
 * RocketMQ 指标绑定器。
 * <p>
 * 通过反射检测 RocketMQ Spring Boot Starter 是否在类路径中，
 * 如果存在则注册 Gauge 指标统计 RocketMQTemplate 和 Listener Container 的 Bean 数量。
 * 使用反射避免硬依赖，类路径中无 RocketMQ 时不会报错。
 * </p>
 *
 * @author InstanceScale
 */
public class RocketMQMetricsBinder implements MeterBinder {

    /** Spring 应用上下文 */
    private final ApplicationContext applicationContext;
    /** 指标名前缀 */
    private final String prefix;

    /**
     * 构造函数。
     *
     * @param applicationContext Spring 应用上下文
     * @param prefix             指标名前缀
     */
    public RocketMQMetricsBinder(ApplicationContext applicationContext, String prefix) {
        this.applicationContext = applicationContext;
        this.prefix = prefix;
    }

    /**
     * 绑定 RocketMQ 相关指标到 Micrometer 注册中心。
     *
     * @param registry Micrometer 指标注册中心
     */
    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder(prefix + ".rocketmq.template.beans", applicationContext, this::countRocketMQTemplates)
                .description("RocketMQTemplate bean count")
                .register(registry);

        Gauge.builder(prefix + ".rocketmq.listener.beans", applicationContext, this::countRocketMQListeners)
                .description("RocketMQ listener container bean count")
                .register(registry);
    }

    private double countRocketMQTemplates(ApplicationContext ctx) {
        try {
            Class<?> templateClass = Class.forName("org.apache.rocketmq.spring.core.RocketMQTemplate");
            Map<String, ?> beans = ctx.getBeansOfType(templateClass);
            return beans.size();
        } catch (ClassNotFoundException e) {
            return 0;
        }
    }

    private double countRocketMQListeners(ApplicationContext ctx) {
        try {
            Class<?> listenerClass = Class.forName(
                    "org.apache.rocketmq.spring.support.DefaultRocketMQListenerContainer");
            Map<String, ?> beans = ctx.getBeansOfType(listenerClass);
            return beans.size();
        } catch (ClassNotFoundException e) {
            return 0;
        }
    }
}
