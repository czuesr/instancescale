package com.instancescale.userlog.sender;

import com.instancescale.userlog.model.UserActionLogMessage;

/**
 * 用户操作日志发送器接口
 * ============================================================
 * 日志持久化策略的核心抽象，采用策略模式，支持多种发送方式。
 *
 * 实现类：
 * - {@link RocketMQUserLogSender}: 通过 RocketMQ 异步发送（生产环境推荐）
 *   - 使用 MQTemplate.sendAsync() 非阻塞投递，不占用业务线程
 *   - 支持延迟发送（sendDelay），满足定时任务场景
 *   - 消息按 actionType.category 作为 tag 路由，消费者按分类过滤
 *
 * - {@link LoggingUserLogSender}: 降级方案，日志仅输出到控制台
 *   - 适用于开发调试环境或 MQ 不可用的场景
 *   - 通过 log.info() 同步写入，由日志框架的 appender 控制异步策略
 *
 * 异步 vs 同步策略对比：
 * ┌──────────────┬──────────────────┬──────────────────────┐
 * │   策略       │   阻塞性能影响     │   数据可靠性          │
 * ├──────────────┼──────────────────┼──────────────────────┤
 * │ RocketMQ     │ 非阻塞（异步）     │ 高（MQ 持久化+重试）  │
 * │ Logging      │ 同步（log.info）   │ 低（仅日志文件）       │
 * └──────────────┴──────────────────┴──────────────────────┘
 *
 * @author instancescale
 */
public interface UserLogSender {

    /**
     * 发送用户操作日志（实时投递）
     * 实现类应保证：
     * 1. 发送失败不抛出异常（吞掉异常，记录错误日志）
     * 2. 线程安全（被 AOP 切面在业务线程中调用）
     * 3. 尽量异步化，不阻塞调用方
     *
     * @param message 日志消息（包含消息信封和实际日志数据）
     */
    void send(UserActionLogMessage message);

    /**
     * 发送用户操作日志（延迟投递）
     * 默认实现降级为实时发送（即忽略延迟参数）。
     * RocketMQUserLogSender 会使用 sendDelay 实现真正的定时投递。
     *
     * 使用场景：
     * - 需要等待业务状态最终一致后再记录日志
     * - 定时任务触发的操作日志延迟入库
     *
     * @param message     日志消息
     * @param delayMillis 延迟时间（毫秒），小于等于 0 时等同于实时发送
     */
    default void sendDelay(UserActionLogMessage message, long delayMillis) {
        send(message);
    }
}