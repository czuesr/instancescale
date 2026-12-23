package com.instancescale.monitor.config;

import com.instancescale.monitor.aspect.MonitoredAspect;
import com.instancescale.monitor.endpoint.LocalMetricsJsonFilter;
import com.instancescale.monitor.endpoint.LocalPrometheusFilter;
import com.instancescale.monitor.endpoint.MetricsJsonController;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.Ordered;
import com.instancescale.monitor.facade.MonitoringFacade;
import com.instancescale.monitor.health.HealthProbe;
import com.instancescale.monitor.health.ProbeHealthIndicator;
import com.instancescale.monitor.metrics.MonitorCoreMetricsBinderConfiguration;
import com.instancescale.monitor.metrics.RedissonMetricsBinder;
import com.instancescale.monitor.metrics.RocketMQMetricsBinder;
import com.instancescale.monitor.metrics.XxlJobMetricsAspect;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.micrometer.metrics.autoconfigure.MeterRegistryCustomizer;
import org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.RestController;

/**
 * 统一监控自动配置。
 */
@AutoConfiguration(after = MetricsAutoConfiguration.class)
@ConditionalOnClass(MeterRegistry.class)
@ConditionalOnProperty(prefix = "instancescale.monitor", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(MonitorProperties.class)
@Import(MonitorCoreMetricsBinderConfiguration.class)
public class MonitorAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(name = "monitorMeterRegistryCustomizer")
    public MeterRegistryCustomizer<MeterRegistry> monitorMeterRegistryCustomizer(
            @Value("${spring.application.name:unknown}") String applicationName,
            MonitorProperties properties) {
        return new MonitorMeterRegistryCustomizer(applicationName, properties.getMetricsPrefix());
    }

    @Bean
    @ConditionalOnProperty(prefix = "instancescale.monitor.monitoring", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(MonitoringFacade.class)
    public MonitoringFacade monitoringFacade(MeterRegistry meterRegistry, MonitorProperties properties) {
        return new MonitoringFacade(meterRegistry, properties.getMetricsPrefix());
    }

    @Bean
    @ConditionalOnProperty(prefix = "instancescale.monitor.monitoring", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(MonitoredAspect.class)
    public MonitoredAspect monitoredAspect(MeterRegistry meterRegistry, MonitorProperties properties) {
        return new MonitoredAspect(meterRegistry, properties.getMetricsPrefix());
    }

    @Bean
    @ConditionalOnProperty(prefix = "instancescale.monitor.health", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnBean(HealthProbe.class)
    @ConditionalOnMissingBean(name = "probeHealthIndicator")
    public HealthIndicator probeHealthIndicator(ObjectProvider<HealthProbe> probes) {
        return new ProbeHealthIndicator(probes.stream().toList());
    }

    @Bean
    @ConditionalOnWebApplication
    @ConditionalOnClass({PrometheusMeterRegistry.class, RestController.class})
    @ConditionalOnProperty(prefix = "instancescale.monitor.api", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(MetricsJsonController.class)
    public MetricsJsonController metricsJsonController(MeterRegistry meterRegistry) {
        return new MetricsJsonController(meterRegistry);
    }

    @Bean
    @ConditionalOnWebApplication
    @ConditionalOnClass({PrometheusMeterRegistry.class, RestController.class})
    @ConditionalOnProperty(prefix = "instancescale.monitor.api", name = "enabled", havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(name = "localMetricsJsonFilter")
    public FilterRegistrationBean<LocalMetricsJsonFilter> localMetricsJsonFilter(MonitorProperties properties) {
        FilterRegistrationBean<LocalMetricsJsonFilter> registration =
                new FilterRegistrationBean<>(new LocalMetricsJsonFilter(properties));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 15);
        return registration;
    }

    @Bean
    @ConditionalOnWebApplication
    @ConditionalOnClass(PrometheusMeterRegistry.class)
    @ConditionalOnMissingBean(name = "localPrometheusFilter")
    public FilterRegistrationBean<LocalPrometheusFilter> localPrometheusFilter() {
        FilterRegistrationBean<LocalPrometheusFilter> registration =
                new FilterRegistrationBean<>(new LocalPrometheusFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 16);
        return registration;
    }

    @Configuration
    @ConditionalOnProperty(prefix = "instancescale.monitor.metrics", name = "redisson", havingValue = "true", matchIfMissing = true)
    @ConditionalOnClass(RedissonClient.class)
    @ConditionalOnBean(RedissonClient.class)
    static class RedissonMetricsConfiguration {
        @Bean
        @ConditionalOnMissingBean(name = "redissonMetricsBinder")
        public MeterBinder redissonMetricsBinder(ObjectProvider<RedissonClient> redissonClient,
                                                 MonitorProperties properties) {
            return new RedissonMetricsBinder(redissonClient.getObject(), properties.getMetricsPrefix());
        }
    }

    @Configuration
    @ConditionalOnProperty(prefix = "instancescale.monitor.metrics", name = "rocketmq", havingValue = "true", matchIfMissing = true)
    @ConditionalOnClass(name = "org.apache.rocketmq.spring.core.RocketMQTemplate")
    @ConditionalOnBean(name = "rocketMQTemplate")
    static class RocketMQMetricsConfiguration {
        @Bean
        @ConditionalOnMissingBean(name = "rocketMQMetricsBinder")
        public MeterBinder rocketMQMetricsBinder(ApplicationContext applicationContext,
                                                 MonitorProperties properties) {
            return new RocketMQMetricsBinder(applicationContext, properties.getMetricsPrefix());
        }
    }

    @Configuration
    @ConditionalOnProperty(prefix = "instancescale.monitor.metrics", name = "xxlJob", havingValue = "true", matchIfMissing = true)
    @ConditionalOnClass(name = "com.xxl.job.core.handler.annotation.XxlJob")
    @EnableAspectJAutoProxy(proxyTargetClass = true)
    static class XxlJobMetricsConfiguration {

        @Bean
        @ConditionalOnMissingBean
        public XxlJobMetricsAspect xxlJobMetricsAspect(MeterRegistry meterRegistry, MonitorProperties properties) {
            return new XxlJobMetricsAspect(meterRegistry, properties.getMetricsPrefix());
        }
    }
}
