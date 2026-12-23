package com.instancescale.ratelimit.spi;

/**
 * 限流策略 SPI 接口。
 * <p>
 * 框架内置内存和 Redis 两种实现，通过 {@code instancescale.ratelimit.mode} 切换。
 * </p>
 *
 * @author InstanceScale
 */
public interface RateLimiter {

    /**
     * 尝试获取一次许可。
     *
     * @param key           限流键
     * @param limit         窗口内最大次数
     * @param windowSeconds 窗口（秒）
     * @return true=放行；false=超限
     */
    boolean tryAcquire(String key, int limit, long windowSeconds);

    /**
     * 当前窗口内剩余次数（超限时为 0）。
     */
    long remaining(String key, int limit, long windowSeconds);
}