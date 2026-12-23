package com.instancescale.monitor.metrics;

import com.instancescale.monitor.config.MonitorProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.binder.jvm.ExecutorServiceMetrics;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 线程池指标自动注册配置。
 * <p>
 * 通过 {@link BeanPostProcessor} 自动检测 Spring 容器中的线程池 Bean，
 * 将其注册到 Micrometer 指标注册中心，自动采集线程池的核心指标：
 * 活跃线程数、最大线程数、队列大小、已完成任务数等。
 * </p>
 * <p>
 * 支持三种线程池类型：
 * <ul>
 *   <li>{@link ThreadPoolTaskExecutor} — Spring 管理的线程池（提取内部 ThreadPoolExecutor）</li>
 *   <li>{@link ThreadPoolExecutor} — 直接注册的 JDK 线程池</li>
 *   <li>{@link ExecutorService} — 其他线程池实现（通过反射注册）</li>
 * </ul>
 * </p>
 *
 * @author InstanceScale
 */
@Configuration
@ConditionalOnProperty(prefix = "instancescale.monitor.metrics", name = "threadPool", havingValue = "true", matchIfMissing = true)
public class ThreadPoolMetricsRegistrar {

    /** 已注册的线程池指标键集合，防止重复注册 */
    private final Set<String> registered = ConcurrentHashMap.newKeySet();

    /**
     * 创建线程池指标注册的 BeanPostProcessor。
     *
     * @param meterRegistry Micrometer 指标注册中心
     * @param properties    监控配置
     * @return {@link BeanPostProcessor} 实例
     */
    @Bean
    public BeanPostProcessor threadPoolMetricsBeanPostProcessor(MeterRegistry meterRegistry, MonitorProperties properties) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof ThreadPoolTaskExecutor taskExecutor) {
                    ThreadPoolExecutor executor = taskExecutor.getThreadPoolExecutor();
                    register(meterRegistry, properties.getMetricsPrefix(), beanName, executor);
                } else if (bean instanceof ThreadPoolExecutor executor) {
                    register(meterRegistry, properties.getMetricsPrefix(), beanName, executor);
                } else if (bean instanceof ExecutorService executorService
                        && !(bean instanceof ThreadPoolExecutor)) {
                    registerExecutorService(meterRegistry, properties.getMetricsPrefix(), beanName, executorService);
                }
                return bean;
            }

            @Override
            public Object postProcessBeforeInitialization(Object bean, String beanName) throws BeansException {
                return BeanPostProcessor.super.postProcessBeforeInitialization(bean, beanName);
            }
        };
    }

    private void register(MeterRegistry registry, String prefix, String beanName, ThreadPoolExecutor executor) {
        String key = prefix + ".threadpool." + beanName;
        if (!registered.add(key)) {
            return;
        }
        ExecutorServiceMetrics.monitor(registry, executor, beanName, Tags.of("name", beanName));
    }

    private void registerExecutorService(MeterRegistry registry, String prefix, String beanName, ExecutorService executorService) {
        String key = prefix + ".executor." + beanName;
        if (!registered.add(key)) {
            return;
        }
        ExecutorServiceMetrics.monitor(registry, executorService, beanName, Tags.of("name", beanName));
    }
}
