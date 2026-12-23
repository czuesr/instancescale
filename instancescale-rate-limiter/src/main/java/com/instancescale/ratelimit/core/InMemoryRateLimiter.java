package com.instancescale.ratelimit.core;

import com.instancescale.ratelimit.spi.RateLimiter;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 基于进程内滑动窗口的内存限流器实现。
 * <p>
 * 按 key 维护时间戳队列（{@link Deque}），仅保留窗口内的记录，
 * 通过 synchronized 保证并发安全。适用于单实例或开发环境。
 * </p>
 * <p>
 * 内置定期清理：每 30 秒扫描一次，移除空桶，防止 {@link ConcurrentHashMap} 无限增长。
 * 多实例部署时应使用 {@link RedisRateLimiter}。
 * </p>
 *
 * @author InstanceScale
 */
public class InMemoryRateLimiter implements RateLimiter {

    /** 清理线程执行间隔（秒） */
    private static final long EVICT_INTERVAL_SECONDS = 30;

    /** 限流桶：key -> 时间戳队列 */
    private final ConcurrentMap<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    /** 定期清理空桶的调度线程 */
    private final ScheduledExecutorService evictor;

    /**
     * 默认构造函数。
     * <p>
     * 启动守护线程定期清理空桶，防止内存泄漏。
     * </p>
     */
    public InMemoryRateLimiter() {
        // 阿里规范：禁止 Executors 工厂；显式单线程调度池 + 命名守护线程
        ThreadFactory factory = new ThreadFactory() {
            private final AtomicInteger seq = new AtomicInteger();

            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "ratelimit-evictor-" + seq.incrementAndGet());
                t.setDaemon(true);
                return t;
            }
        };
        ScheduledThreadPoolExecutor pool = new ScheduledThreadPoolExecutor(1, factory);
        pool.setRemoveOnCancelPolicy(true);
        this.evictor = pool;
        this.evictor.scheduleWithFixedDelay(this::evict, EVICT_INTERVAL_SECONDS, EVICT_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    /**
     * 尝试获取一次许可（滑动窗口算法）。
     * <p>
     * 流程：清理过期记录 -> 检查窗口内请求数是否超限 -> 未超限则记录当前时间戳。
     * </p>
     *
     * @param key           限流键
     * @param limit         窗口内最大允许次数
     * @param windowSeconds 滑动窗口大小（秒）
     * @return true=放行，false=超限
     */
    @Override
    public boolean tryAcquire(String key, int limit, long windowSeconds) {
        long now = System.currentTimeMillis();
        long windowStart = now - windowSeconds * 1000L;
        Deque<Long> deque = buckets.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (deque) {
            prune(deque, windowStart);
            if (deque.size() >= limit) {
                return false;
            }
            deque.addLast(now);
            return true;
        }
    }

    /**
     * 获取当前窗口内剩余可用次数。
     *
     * @param key           限流键
     * @param limit         窗口内最大允许次数
     * @param windowSeconds 滑动窗口大小（秒）
     * @return 剩余可用次数，至少为 0
     */
    @Override
    public long remaining(String key, int limit, long windowSeconds) {
        long now = System.currentTimeMillis();
        long windowStart = now - windowSeconds * 1000L;
        Deque<Long> deque = buckets.get(key);
        if (deque == null) {
            return limit;
        }
        synchronized (deque) {
            prune(deque, windowStart);
            return Math.max(0, limit - deque.size());
        }
    }

    /**
     * 清理过期记录（窗口滑动）。被同步块保护，调用方无需再锁。
     */
    private void prune(Deque<Long> deque, long windowStart) {
        while (!deque.isEmpty() && deque.peekFirst() < windowStart) {
            deque.removeFirst();
        }
    }

    /**
     * 定期清理空桶，防止 ConcurrentHashMap 无限增长。
     */
    private void evict() {
        Iterator<Map.Entry<String, Deque<Long>>> it = buckets.entrySet().iterator();
        while (it.hasNext()) {
            Deque<Long> deque = it.next().getValue();
            synchronized (deque) {
                if (deque.isEmpty()) {
                    it.remove();
                }
            }
        }
    }

    /**
     * 关闭清理线程。应用关闭时调用。
     */
    public void shutdown() {
        evictor.shutdown();
    }
}