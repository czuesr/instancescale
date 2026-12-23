/**
 * {@code RateLimiter} 的三种实现。
 * <ul>
 *   <li>{@code RedisSlidingWindowRateLimiter}：Redis ZSET 滑动窗口，Redis 模式的默认算法</li>
 *   <li>{@code RedisRateLimiter}：Redis 固定窗口（{@code INCR} + {@code EXPIRE}），只兼容旧部署</li>
 *   <li>{@code InMemoryRateLimiter}：进程内滑动窗口，配额不跨实例</li>
 * </ul>
 * <p>
 * Redis 固定窗口与滑动窗口在 Redis 异常时都读取 {@code failOpen}（默认拒绝）。
 * 超限由切面抛出，Web 层转 HTTP 429。往返见仓库根 {@code HOTPATH.md}。
 * </p>
 */
package com.instancescale.ratelimit.core;
