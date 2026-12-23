package com.instancescale.userlog.sender;

import com.alibaba.fastjson2.JSON;
import com.instancescale.userlog.model.UserActionLog;
import com.instancescale.userlog.model.UserActionLogMessage;
import lombok.extern.slf4j.Slf4j;

/**
 * 日志打印发送器（降级方案）
 * ============================================================
 * 当 classpath 中没有 MQ 相关依赖或未配置 RocketMQ 时，
 * 自动降级为本实现，将用户操作日志通过 log.info() 输出到日志框架。
 *
 * 适用场景：
 * - 本地开发调试环境
 * - MQ 不可用时的降级处理
 * - 轻量级项目不需要 MQ 持久化
 *
 * 与 RocketMQUserLogSender 的对比：
 * ┌──────────────┬─────────────────────────────────────────────┐
 * │   Logging    │  同步写入，由 logback/async appender 控制异步   │
 * │   RocketMQ   │  真正的异步投递，MQ 持久化，支持消费者重试       │
 * └──────────────┴─────────────────────────────────────────────┘
 *
 * 日志格式：[UserLog] {"messageId":"xxx","logData":{...}}
 * 使用 fastjson2 将完整消息 JSON 序列化后输出。
 *
 * @author instancescale
 */
@Slf4j
public class LoggingUserLogSender implements UserLogSender {

    /**
     * 将日志消息序列化后输出到日志框架
     * 仅在 info 级别输出，生产环境建议配置异步 appender 避免阻塞业务线程。
     *
     * @param message 日志消息（包含消息信封和实际日志数据）
     */
    @Override
    public void send(UserActionLogMessage message) {
        log.info("[UserLog] {}", JSON.toJSONString(message));
    }
}
