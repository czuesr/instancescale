package com.instancescale.job.local;

/**
 * 本地 {@code @AutoJob} 的执行互斥。多实例时由 Redis/Redisson 实现，单实例直接执行。
 */
@FunctionalInterface
public interface LocalJobGuard {

    /**
     * 尝试独占执行任务。
     *
     * @param handler 任务标识
     * @param task    实际业务
     * @return true 本实例执行了任务；false 其它实例已持有锁，本轮跳过
     */
    boolean runExclusive(String handler, Runnable task);
}
