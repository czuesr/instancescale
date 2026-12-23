/**
 * 关注流核心：收件箱 push、大 V 发件箱 pull、点赞 Set。
 * <p>
 * {@code FeedTimeline} 与 {@code LikeGuard} 把多次 Redis 命令收成一次 pipeline 或一条 Lua。
 * 写失败只打 error 日志（fail-open），不抛进业务事务。
 * 指标在 {@code FeedMetrics}（push / scroll / like / redis.errors）；没有 {@code MeterRegistry} 时为空操作。
 * 往返见仓库根 {@code HOTPATH.md}，能力与 {@code likeTtl} 见 {@code CAPABILITY.md}。
 */
package com.instancescale.feed.core;
