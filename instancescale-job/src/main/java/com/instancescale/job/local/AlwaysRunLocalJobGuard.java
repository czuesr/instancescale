package com.instancescale.job.local;

/**
 * 无分布式锁时的回退：每个实例都会执行。仅适合单实例或幂等任务。
 */
public final class AlwaysRunLocalJobGuard implements LocalJobGuard {

    @Override
    public boolean runExclusive(String handler, Runnable task) {
        task.run();
        return true;
    }
}
