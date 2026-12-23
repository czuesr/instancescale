package com.instancescale.feed.config;

import com.instancescale.feed.core.FeedMetrics;
import com.instancescale.feed.core.FeedTimeline;
import com.instancescale.feed.core.LikeGuard;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Feed 自动装配：注册 {@link FeedMetrics}、{@link FeedTimeline}、{@link LikeGuard}。
 * <p>
 * {@code instancescale.feed.enabled=true}（默认）且 classpath 有 {@code StringRedisTemplate} 时生效。
 * 没有 {@code MeterRegistry} 时指标 Bean 为 {@link FeedMetrics#NOOP}。
 * 三个 Bean 都可被宿主用 {@code @ConditionalOnMissingBean} 替换。
 * </p>
 */
@AutoConfiguration(after = DataRedisAutoConfiguration.class)
@ConditionalOnClass(StringRedisTemplate.class)
@ConditionalOnProperty(prefix = "instancescale.feed", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(FeedProperties.class)
public class FeedAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public FeedMetrics feedMetrics(ObjectProvider<MeterRegistry> registryProvider) {
        MeterRegistry registry = registryProvider.getIfAvailable();
        return registry == null ? FeedMetrics.NOOP : new FeedMetrics(registry);
    }

    @Bean
    @ConditionalOnMissingBean
    public FeedTimeline feedTimeline(StringRedisTemplate redis, FeedProperties properties, FeedMetrics feedMetrics) {
        return new FeedTimeline(redis, properties, feedMetrics);
    }

    @Bean
    @ConditionalOnMissingBean
    public LikeGuard likeGuard(StringRedisTemplate redis, FeedProperties properties, FeedMetrics feedMetrics) {
        return new LikeGuard(redis, properties, feedMetrics);
    }
}
