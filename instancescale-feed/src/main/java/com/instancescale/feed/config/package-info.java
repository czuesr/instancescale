/**
 * {@code instancescale.feed} 自动装配与配置。
 * <p>
 * {@code FeedAutoConfiguration} 在 {@code StringRedisTemplate} 可用且 {@code enabled=true}（默认）时，
 * 注册时间线、点赞守卫和指标。三个 Bean 都可用 {@code @ConditionalOnMissingBean} 替换。
 * 键前缀、收件箱/发件箱 TTL、页大小、大 V 阈值、点赞 Set {@code likeTtl}（默认 180 天）在 {@code FeedProperties}。
 */
package com.instancescale.feed.config;
