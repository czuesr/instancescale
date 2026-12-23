package com.instancescale.monitor.metrics;

import com.instancescale.monitor.config.MonitorProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import io.micrometer.core.instrument.binder.jvm.ClassLoaderMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmCompilationMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmGcMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmHeapPressureMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmMemoryMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmThreadMetrics;
import io.micrometer.core.instrument.binder.system.ProcessorMetrics;
import io.micrometer.core.instrument.binder.system.UptimeMetrics;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;

/**
 * 核心指标补绑：JVM / 进程。Hikari 补绑拆到独立配置，避免无 HikariCP 时类加载失败。
 */
@Slf4j
@Configuration
@ConditionalOnProperty(prefix = "instancescale.monitor", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MonitorCoreMetricsBinderConfiguration implements ApplicationListener<ApplicationReadyEvent> {

    private final MeterRegistry meterRegistry;
    private final MonitorProperties.Metrics metricsFlags;

    public MonitorCoreMetricsBinderConfiguration(MeterRegistry meterRegistry, MonitorProperties properties) {
        this.meterRegistry = meterRegistry;
        this.metricsFlags = properties.getMetrics();
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        List<MeterBinder> bound = new ArrayList<>();
        if (metricsFlags.isJvm() && isMissing("jvm.memory.used")) {
            bindAll(bound,
                    new JvmMemoryMetrics(),
                    new JvmGcMetrics(),
                    new JvmHeapPressureMetrics(),
                    new JvmThreadMetrics(),
                    new JvmCompilationMetrics(),
                    new ClassLoaderMetrics());
        }
        if (metricsFlags.isProcess() && isMissing("process.uptime")) {
            bindAll(bound, new ProcessorMetrics(), new UptimeMetrics());
        }
        if (!bound.isEmpty()) {
            log.info("[instancescale-monitor] 已补绑 {} 组核心指标: {}", bound.size(),
                    bound.stream().map(b -> b.getClass().getSimpleName()).toList());
        }
    }

    private boolean isMissing(String probeName) {
        return meterRegistry.find(probeName).meters().isEmpty();
    }

    private void bindAll(List<MeterBinder> bound, MeterBinder... binders) {
        for (MeterBinder binder : binders) {
            binder.bindTo(meterRegistry);
            bound.add(binder);
        }
    }

    @Configuration
    @ConditionalOnClass(name = "com.zaxxer.hikari.HikariDataSource")
    @ConditionalOnProperty(prefix = "instancescale.monitor", name = "enabled", havingValue = "true", matchIfMissing = true)
    static class HikariMetricsReadyListenerConfiguration {

        @Bean
        ApplicationListener<ApplicationReadyEvent> hikariMetricsReadyListener(
                MeterRegistry meterRegistry,
                MonitorProperties properties,
                ObjectProvider<DataSource> dataSourceProvider) {
            return event -> {
                if (!properties.getMetrics().isHikaricp()) {
                    return;
                }
                if (!meterRegistry.find("hikaricp.connections").meters().isEmpty()) {
                    return;
                }
                DataSource dataSource = dataSourceProvider.getIfAvailable();
                HikariMetricsBinder.bindIfPossible(meterRegistry, dataSource);
            };
        }
    }
}
