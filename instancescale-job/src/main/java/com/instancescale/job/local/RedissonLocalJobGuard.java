package com.instancescale.job.local;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.TimeUnit;

/**
 * 多实例互斥：同一 handler 同一时刻只允许一个副本执行。
 * 使用 Redisson 看门狗续期，任务结束后释放。
 */
public class RedissonLocalJobGuard implements LocalJobGuard {

    private static final Logger log = LoggerFactory.getLogger(RedissonLocalJobGuard.class);
    private static final String KEY_PREFIX = "instancescale:job:lock:";

    private final RedissonClient redissonClient;

    public RedissonLocalJobGuard(RedissonClient redissonClient) {
        this.redissonClient = redissonClient;
    }

    @Override
    public boolean runExclusive(String handler, Runnable task) {
        RLock lock = redissonClient.getLock(KEY_PREFIX + handler);
        boolean locked = false;
        try {
            locked = lock.tryLock(0, TimeUnit.SECONDS);
            if (!locked) {
                log.debug("[LocalAutoJob] skip handler={}, lock held by another instance", handler);
                return false;
            }
            task.run();
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("[LocalAutoJob] lock interrupted handler={}", handler);
            return false;
        } finally {
            if (locked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}
