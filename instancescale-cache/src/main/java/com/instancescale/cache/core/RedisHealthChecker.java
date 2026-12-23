package com.instancescale.cache.core;

import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.lang.Nullable;
import org.springframework.scheduling.annotation.Scheduled;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Redis 健康检查器
 *
 * <p>核心组件：通过定时 PING 检测 Redis 连接状态，当 Redis 不可用时标记为不健康，
 * 触发缓存降级到本地 Caffeine；当 Redis 恢复后自动切换回 Redis。</p>
 *
 * <p>工作原理：</p>
 * <ul>
 *   <li>使用 AtomicBoolean 保证状态变更的线程安全性（CAS 操作）</li>
 *   <li>定时任务默认每 10 秒执行一次 PING 检查（可通过配置调整）</li>
 *   <li>首次构造时立即执行一次健康检查</li>
 *   <li>当 Redis 从不健康恢复到健康时，触发 onRedisRecovered 回调</li>
 * </ul>
 *
 * <p>状态转换：</p>
 * <pre>
 *   健康(true) --[PING失败]--> 不健康(false) --[PING成功]--> 健康(true)
 *                                      ↑                          |
 *                                      └──── 执行恢复回调 ────────┘
 * </pre>
 */
@Slf4j
public class RedisHealthChecker {

    /** Redis 连接工厂，用于创建 PING 测试连接 */
    private final RedisConnectionFactory redisConnectionFactory;

    /** Redis 健康状态标记，true=健康，false=不健康（需降级到 Caffeine） */
    private final AtomicBoolean healthy = new AtomicBoolean(true);

    /** Redis 恢复回调，当 Redis 从故障恢复时执行（用于触发缓存恢复逻辑） */
    @Setter
    @Nullable
    private Runnable onRedisRecovered;

    /**
     * 构造函数
     *
     * <p>初始化时立即执行一次健康检查，确定 Redis 初始状态。</p>
     *
     * @param redisConnectionFactory Redis 连接工厂
     */
    public RedisHealthChecker(RedisConnectionFactory redisConnectionFactory) {
        this.redisConnectionFactory = redisConnectionFactory;
        // 构造时立即检查 Redis 初始健康状态
        doCheckHealth();
    }

    /**
     * 查询 Redis 当前健康状态
     *
     * @return true 表示 Redis 健康可用，false 表示 Redis 不可用需降级
     */
    public boolean isRedisHealthy() {
        return healthy.get();
    }

    /**
     * 手动标记 Redis 为不健康状态
     *
     * <p>当缓存操作（get/put/evict 等）捕获到 Redis 异常时调用此方法，
     * 触发缓存降级到本地 Caffeine。使用 CAS 操作保证只标记一次。</p>
     */
    public void markUnhealthy() {
        if (healthy.compareAndSet(true, false)) {
            log.error("Redis 已标记为不健康状态，缓存降级到本地 Caffeine");
        }
    }

    /**
     * 定时健康检查任务
     *
     * <p>由 Spring @Scheduled 定时触发，默认间隔 10 秒（可配置）。
     * 每次执行 PING 命令检测 Redis 连接状态。</p>
     */
    @Scheduled(fixedDelayString = "${instancescale.cache.fallback.health-check-interval:10000}")
    public void checkHealth() {
        doCheckHealth();
    }

    /**
     * 执行 Redis 健康检查的实际逻辑
     *
     * <p>通过获取 Redis 连接并执行 PING 命令来检测 Redis 是否可用。
     * 检查过程中会记录状态变化，并在 Redis 恢复时触发回调。</p>
     */
    private void doCheckHealth() {
        RedisConnection connection = null;
        try {
            // 获取 Redis 连接并执行 PING 命令
            connection = redisConnectionFactory.getConnection();
            String pong = connection.ping();
            // 记录之前是否处于不健康状态
            boolean wasUnhealthy = !healthy.get();
            // 设置为健康状态
            healthy.set(true);
            // 如果之前是不健康的，说明 Redis 已恢复，执行恢复回调
            if (wasUnhealthy) {
                log.info("Redis 连接已恢复，缓存切换回 Redis, ping={}", pong);
                if (onRedisRecovered != null) {
                    try {
                        onRedisRecovered.run();
                    } catch (Exception e) {
                        log.warn("执行 Redis 恢复回调失败: {}", e.getMessage());
                    }
                }
            }
        } catch (Exception e) {
            // PING 失败，使用 CAS 操作标记为不健康（只标记一次）
            if (healthy.compareAndSet(true, false)) {
                log.error("Redis 健康检查失败，缓存降级到本地 Caffeine: {}", e.getMessage(), e);
            }
        } finally {
            // 确保关闭 Redis 连接，避免连接泄漏
            if (connection != null) {
                try {
                    connection.close();
                } catch (Exception e) {
                    log.debug("关闭 Redis 连接失败: {}", e.getMessage());
                }
            }
        }
    }

    /**
     * 获取 Redis 健康状态描述（用于监控/诊断）
     *
     * @return 格式化的健康状态字符串
     */
    public String getHealthStatus() {
        return "healthy=" + healthy.get();
    }
}
