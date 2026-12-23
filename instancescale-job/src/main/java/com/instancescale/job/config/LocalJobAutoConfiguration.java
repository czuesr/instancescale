package com.instancescale.job.config;

import com.instancescale.job.local.AlwaysRunLocalJobGuard;
import com.instancescale.job.local.LocalAutoJobRegistrar;
import com.instancescale.job.local.LocalJobGuard;
import com.instancescale.job.local.RedissonLocalJobGuard;
import io.micrometer.core.instrument.MeterRegistry;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * 本地 Cron 调度（默认）：无需 XXL Admin。
 * classpath 存在 Redisson 且容器中有 {@link RedissonClient} 时，任务跨实例互斥。
 */
@AutoConfiguration
@AutoConfigureAfter(name = {
        "org.redisson.spring.starter.RedissonAutoConfigurationV2",
        "org.redisson.spring.starter.RedissonAutoConfigurationV4"
})
@EnableScheduling
@ConditionalOnExpression("'${instancescale.job.enabled:true}'.equalsIgnoreCase('true') && '${instancescale.job.mode:local}'.equalsIgnoreCase('local')")
@EnableConfigurationProperties(JobProperties.class)
public class LocalJobAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(LocalJobAutoConfiguration.class);

    @Bean(name = "instancescaleLocalJobScheduler", destroyMethod = "shutdown")
    @ConditionalOnMissingBean(name = "instancescaleLocalJobScheduler")
    public ThreadPoolTaskScheduler instancescaleLocalJobScheduler(JobProperties properties) {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(Math.max(1, properties.getLocalPoolSize()));
        scheduler.setThreadNamePrefix("instancescale-job-");
        scheduler.setRemoveOnCancelPolicy(true);
        scheduler.initialize();
        return scheduler;
    }

    @Configuration
    @ConditionalOnClass(RedissonClient.class)
    static class RedissonJobGuardConfiguration {

        @Bean
        @ConditionalOnBean(RedissonClient.class)
        @ConditionalOnMissingBean(LocalJobGuard.class)
        public LocalJobGuard redissonLocalJobGuard(RedissonClient redissonClient) {
            log.info("[LocalAutoJob] using Redisson lock for multi-instance exclusion");
            return new RedissonLocalJobGuard(redissonClient);
        }
    }

    @Bean
    @ConditionalOnMissingBean(LocalJobGuard.class)
    public LocalJobGuard alwaysRunLocalJobGuard() {
        log.warn("[LocalAutoJob] RedissonClient not found; @AutoJob runs on every instance. Add Redis/Redisson for multi-instance exclusion.");
        return new AlwaysRunLocalJobGuard();
    }

    @Bean
    @ConditionalOnMissingBean
    public LocalAutoJobRegistrar localAutoJobRegistrar(
            @Qualifier("instancescaleLocalJobScheduler") ThreadPoolTaskScheduler instancescaleLocalJobScheduler,
            LocalJobGuard localJobGuard,
            ObjectProvider<MeterRegistry> meterRegistry) {
        return new LocalAutoJobRegistrar(instancescaleLocalJobScheduler, localJobGuard, meterRegistry.getIfAvailable());
    }
}
