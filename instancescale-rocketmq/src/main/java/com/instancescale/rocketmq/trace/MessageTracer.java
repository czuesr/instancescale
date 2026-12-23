package com.instancescale.rocketmq.trace;

import com.instancescale.rocketmq.core.message.MQMessage;
import com.instancescale.rocketmq.core.message.MQSendResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

/**
 * 消息追踪器
 * <p>
 * 统一管理 MQ 消息发送/消费/重试/幂等跳过等关键链路的日志输出。
 * 通过 MDC 获取当前线程的 traceId，实现分布式链路追踪能力。
 * 所有方法均以 [MQ-Trace] 为前缀，便于日志检索和链路串联。
 * </p>
 *
 * <p>核心职责：
 * <ul>
 *   <li>记录消息发送成功/失败的完整上下文（topic、tag、messageId、businessKey、耗时等）</li>
 *   <li>记录消息消费开始/成功/失败的生命周期事件</li>
 *   <li>记录重复消息跳过的幂等行为</li>
 *   <li>消费失败时标记是否将触发重试（willRetry）</li>
 * </ul>
 * </p>
 */
public class MessageTracer {
    private static final Logger log = LoggerFactory.getLogger(MessageTracer.class);

    /**
     * 从 MDC（Mapped Diagnostic Context）获取当前链路追踪 ID。
     * 若不存在或为空白，则返回 "-" 作为占位符。
     *
     * @return 当前 traceId 或 "-"
     */
    private static String traceId() {
        String traceId = MDC.get("traceId");
        return traceId != null && !traceId.isBlank() ? traceId : "-";
    }

    /**
     * 追踪消息发送成功事件
     * <p>记录完整的发送上下文，包括目标 topic/tag、业务键、消息 ID、Broker 消息 ID、发送耗时等。</p>
     *
     * @param topic    目标 Topic
     * @param tag      消息 Tag（可为 null）
     * @param message  发送的 MQMessage 对象
     * @param result   发送结果
     * @param costMs   发送耗时（毫秒）
     * @param <T>      消息体类型
     */
    public <T> void traceSend(String topic, String tag, MQMessage<T> message, MQSendResult result, long costMs) {
        if (log.isInfoEnabled()) {
            log.info("[MQ-Trace] 发送消息: topic={}, tag={}, messageId={}, businessKey={}, traceId={}, success={}, msgId={}, costMs={}",
                    topic, tag, message.getMessageId(), message.getBusinessKey(), traceId(), result.isSuccess(), result.getMsgId(), costMs);
        }
    }

    /**
     * 追踪消息发送失败事件
     * <p>记录发送异常的完整上下文，包括异常堆栈，用于问题排查。</p>
     *
     * @param topic    目标 Topic
     * @param tag      消息 Tag
     * @param message  发送的 MQMessage 对象
     * @param error    发送异常
     * @param costMs   发送耗时（毫秒）
     * @param <T>      消息体类型
     */
    public <T> void traceSendFail(String topic, String tag, MQMessage<T> message, Throwable error, long costMs) {
        log.error("[MQ-Trace] 发送消息失败: topic=" + topic + ", tag=" + tag + ", messageId=" + message.getMessageId() + ", businessKey=" + message.getBusinessKey()
                + ", traceId=" + traceId() + ", costMs=" + costMs + ", error=" + error, error);
    }

    /**
     * 追踪消息消费开始事件
     * <p>在消费者接收到消息时记录，包含重试次数信息，用于监控消费积压和重试情况。</p>
     *
     * @param topic           消息 Topic
     * @param tag             消息 Tag
     * @param messageId       业务消息 ID
     * @param businessKey     业务键
     * @param reconsumeTimes  当前重试次数（0 表示首次消费）
     */
    public void traceConsumeStart(String topic, String tag, String messageId, String businessKey, int reconsumeTimes) {
        if (log.isDebugEnabled()) {
            log.info("[MQ-Trace] 开始消费: topic={}, tag={}, messageId={}, businessKey={}, traceId={}, reconsumeTimes={}",
                    topic, tag, messageId, businessKey, traceId(), reconsumeTimes);
        }
    }

    /**
     * 追踪消息消费成功事件
     *
     * @param topic      消息 Topic
     * @param tag        消息 Tag
     * @param messageId  业务消息 ID
     * @param costMs     消费耗时（毫秒）
     */
    public void traceConsumeSuccess(String topic, String tag, String messageId, long costMs) {
        if (log.isInfoEnabled()) {
            log.info("[MQ-Trace] 消费成功: topic={}, tag={}, messageId={}, costMs={}", topic, tag, messageId, costMs);
        }
    }

    /**
     * 追踪消息消费失败事件
     * <p>记录消费异常及是否将触发重试（willRetry），用于监控告警。</p>
     *
     * @param topic      消息 Topic
     * @param tag        消息 Tag
     * @param messageId  业务消息 ID
     * @param error      消费异常
     * @param costMs     消费耗时（毫秒）
     * @param willRetry  是否将触发重试
     */
    public void traceConsumeFail(String topic, String tag, String messageId, Throwable error, long costMs, boolean willRetry) {
        log.error("[MQ-Trace] 消费失败: topic=" + topic + ", tag=" + tag + ", messageId=" + messageId + ", costMs=" + costMs + ", willRetry="
                + willRetry + ", error=" + error, error);
    }

    /**
     * 追踪重复消息跳过事件
     * <p>幂等检查发现消息已消费时调用，记录跳过行为。</p>
     *
     * @param topic      消息 Topic
     * @param tag        消息 Tag
     * @param messageId  业务消息 ID
     */
    public void traceDuplicate(String topic, String tag, String messageId) {
        log.info("[MQ-Trace] 重复消息已跳过: topic={}, tag={}, messageId={}", topic, tag, messageId);
    }
}