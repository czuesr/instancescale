package com.instancescale.feign.retry;

import feign.RetryableException;
import feign.Retryer;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 增强型 Feign 重试器
 * ============================================================
 * 实现 Feign Retryer 接口，提供指数退避 + 随机抖动的重试策略。
 *
 * 重试策略对比：
 * ┌─────────────────┬──────────────────┬──────────────────────┐
 * │   Feign 默认     │   EnhancedRetryer │   优势               │
 * ├─────────────────┼──────────────────┼──────────────────────┤
 * │   线性退避       │   指数退避        │   避免雪崩效应        │
 * │   固定间隔       │   +随机抖动       │   避免重试风暴        │
 * │   无最大退避限制  │   最大退避上限     │   控制最长等待时间    │
 * │   无调用方标识    │   callerService   │   便于日志追踪        │
 * └─────────────────┴──────────────────┴──────────────────────┘
 *
 * 指数退避公式：
 *   backoff = initialBackoff * multiplier^attempt
 *   实际等待 = backoff * jitterFactor (0.75~1.25 随机)
 *
 * 示例（默认配置 maxAttempts=3, initialBackoff=100ms, multiplier=2.0）：
 *   第1次重试：等待 ~75~125ms
 *   第2次重试：等待 ~150~250ms
 *   第3次重试：达到最大重试次数，抛出异常
 *
 * Feign 重试机制工作原理：
 * ┌──────────────────────────────────────────────────────────┐
 * │  1. Client.execute() 抛出 RetryableException              │
 * │  2. SynchronousMethodHandler 捕获异常                     │
 * │  3. retryer.continueOrPropagate(e) 被调用                 │
 * │  4a. 未达上限：Thread.sleep(backoff) → 重试               │
 * │  4b. 已达上限：重新抛出异常 → 降级或报错                    │
 * └──────────────────────────────────────────────────────────┘
 *
 * 线程安全：
 * 每次 Feign Client 调用会 clone() 一个新实例，因此 attempt 计数器
 * 不会跨调用共享，线程安全由 Feign 框架保证。
 *
 * @author instancescale
 */
@Slf4j
public class EnhancedRetryer implements Retryer {

    /** 最大重试次数（包含首次调用） */
    @Getter
    private final int maxAttempts;

    /** 初始退避时间（毫秒） */
    private final long initialBackoffMs;

    /** 最大退避时间上限（毫秒），防止指数增长导致过长等待 */
    private final long maxBackoffMs;

    /** 退避时间乘数（通常设为 2.0，即每次翻倍） */
    private final double multiplier;

    /** 调用方服务名称，用于日志追踪 */
    private final String callerServiceName;

    /** 当前重试次数（从 1 开始计数） */
    @Getter
    private int attempt;

    /** 当前退避时间（毫秒），随重试次数指数增长 */
    private long currentBackoffMs;

    /**
     * 默认构造：最多重试3次，初始退避100ms，最大退避1s，退避乘数2.0
     */
    public EnhancedRetryer() {
        this(3, 100, 1000, 2.0);
    }

    public EnhancedRetryer(int maxAttempts, long initialBackoffMs, long maxBackoffMs, double multiplier) {
        this(maxAttempts, initialBackoffMs, maxBackoffMs, multiplier, "unknown");
    }

    public EnhancedRetryer(int maxAttempts, long initialBackoffMs, long maxBackoffMs, double multiplier, String callerServiceName) {
        this.maxAttempts = maxAttempts;
        this.initialBackoffMs = initialBackoffMs;
        this.maxBackoffMs = maxBackoffMs;
        this.multiplier = multiplier;
        this.callerServiceName = callerServiceName != null ? callerServiceName : "unknown";
        this.attempt = 1;
        this.currentBackoffMs = initialBackoffMs;
    }

    /**
     * 核心方法：决定继续重试还是传播异常
     * 【Feign 重试机制核心】
     *
     * Feign 重试工作原理：
     * 1. Client.execute() 抛出 RetryableException
     * 2. SynchronousMethodHandler 捕获异常
     * 3. retryer.continueOrPropagate(e) 被调用
     * 4a. 未达上限：Thread.sleep(backoff) → 重试（返回，等待下次调用）
     * 4b. 已达上限：重新抛出异常 → 降级或报错
     *
     * 指数退避公式：
     *   backoff = initialBackoff * multiplier^attempt
     *   实际等待 = backoff * jitterFactor (0.75~1.25 随机)
     *
     * @param e 可重试的异常（包含请求信息和原始异常）
     * @throws RetryableException 当达到最大重试次数时，重新抛出异常
     */
    @Override
    public void continueOrPropagate(RetryableException e) {
        if (attempt >= maxAttempts) {
            // 达到最大重试次数，放弃重试，抛出异常由降级处理
            log.warn("[feign][retry] caller={} 已达最大重试次数 {}, 放弃 | method={} url={} error={}",
                    callerServiceName,
                    maxAttempts,
                    e.method(),
                    extractUrl(e),
                    e.getMessage());
            throw e;
        }

        // 计算带随机抖动的退避时间（避免多个客户端同时重试造成"重试风暴"）
        // jitterFactor 范围 0.75~1.25，在退避时间的 ±25% 范围内随机波动
        long backoffWithJitter = calculateBackoffWithJitter();

        log.info("[feign][retry] caller={} 第 {}/{} 次重试 wait={}ms | method={} url={} error={}",
                callerServiceName,
                attempt, maxAttempts,
                backoffWithJitter,
                e.method(),
                extractUrl(e),
                e.getMessage());

        try {
            // 阻塞当前线程等待退避时间（线程级等待，不释放连接）
            Thread.sleep(backoffWithJitter);
        } catch (InterruptedException interrupted) {
            // 线程被中断：恢复中断标志，抛出原始异常（防止中断丢失）
            Thread.currentThread().interrupt();
            throw e;
        }

        attempt++;
        // 下一次退避时间 = 当前时间 * 乘数，不超过最大退避上限
        // 示例：100ms → 200ms → 400ms（multiplier=2.0），但不超过 maxBackoffMs
        currentBackoffMs = Math.min((long) (currentBackoffMs * multiplier), maxBackoffMs);
    }

    /**
     * 克隆重试器实例
     * Feign 在每次调用时会 clone 一个新的 Retryer，确保状态隔离。
     */
    @Override
    public Retryer clone() {
        return new EnhancedRetryer(maxAttempts, initialBackoffMs, maxBackoffMs, multiplier, callerServiceName);
    }

    /**
     * 计算带随机抖动的退避时间
     * jitterFactor 范围：0.75 ~ 1.25（即在退避时间的 ±25% 范围内随机波动）
     * 目的：避免多个客户端同时重试造成"重试风暴"
     */
    private long calculateBackoffWithJitter() {
        double jitterFactor = 0.75 + (ThreadLocalRandom.current().nextDouble() * 0.5);
        return (long) (currentBackoffMs * jitterFactor);
    }

    /**
     * 从异常中提取 URL 信息（用于日志）
     */
    private String extractUrl(RetryableException e) {
        if (e.request() != null) {
            return e.request().url();
        }
        return "unknown";
    }

}
