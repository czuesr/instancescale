package com.instancescale.userlog.sender;

import com.instancescale.rocketmq.config.RocketMQProperties;
import com.instancescale.rocketmq.core.message.MQMessage;
import com.instancescale.rocketmq.template.MQTemplate;
import com.instancescale.userlog.config.UserLogProperties;
import com.instancescale.userlog.model.UserActionLog;
import com.instancescale.userlog.model.UserActionLogMessage;
import com.instancescale.userlog.mq.body.UserLogMqBody;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.rocketmq.spring.core.RocketMQTemplate;

/**
 * RocketMQ 用户操作日志发送器
 * ============================================================
 * 基于 RocketMQ 的异步日志投递实现，是生产环境的推荐方案。
 *
 * 异步发送机制：
 *   1. 消息转换：UserActionLogMessage -> UserLogMqBody -> MQMessage（信封封装）
 *   2. Topic/Tag 解析：
 *      - topic: 从 RocketMQProperties 解析（支持环境变量）
 *      - tag:   使用 actionType.getCategory()（如 "account"）
 *   3. 异步投递：MQTemplate.sendAsync() 非阻塞发送
 *   4. 结果处理：whenComplete() 回调记录成功/失败日志
 *
 * Tag 路由设计：
 * 每个操作类型枚举都有一个 category（如 LOGIN->account），
 * 该 category 作为 RocketMQ 的 tag，消费者可以按 tag 过滤：
 *   consumer.registerMessageListener(TAG, "account", listener);
 * 这样不同分类的操作日志可以被不同的消费者处理。
 *
 * 消息去重：
 * 使用 UserActionLogMessage.messageId（UUID）作为 MQ 消息的 messageId，
 * 消费端可根据该 ID 做幂等去重。
 *
 * @author instancescale
 */
@Slf4j
public class RocketMQUserLogSender implements UserLogSender {

    /** MQ 模板工具，封装了 sendAsync/sendDelay 等异步发送方法 */
    private final MQTemplate mqTemplate;

    /** RocketMQ 配置属性，用于解析 topic 名称（支持环境变量替换） */
    private final RocketMQProperties rocketMqProperties;

    /** 用户日志模块配置（topic、consumerGroup 等） */
    private final UserLogProperties properties;

    public RocketMQUserLogSender(MQTemplate mqTemplate, RocketMQProperties rocketMqProperties, UserLogProperties properties) {
        this.mqTemplate = mqTemplate;
        this.rocketMqProperties = rocketMqProperties;
        this.properties = properties;
    }

    /**
     * 异步发送用户操作日志
     * 使用 sendAsync() 非阻塞投递，通过 whenComplete() 回调处理发送结果。
     * 发送失败不会抛出异常，仅记录错误日志，确保不影响业务线程。
     */
    @Override
    public void send(UserActionLogMessage message) {
        if (message == null || message.getLogData() == null) {
            log.warn("[UserLog] Message or logData is null, skip sending");
            return;
        }
        try {
            // 【Topic 解析】支持环境变量替换，如 ${ROCKETMQ_TOPIC} → 实际环境值
            String topic = rocketMqProperties.resolveTopic(properties.getMq().getTopic());
            // 【Tag 路由】使用操作类型分类作为 tag（如 LOGIN→account），消费者可按 tag 过滤
            String tag = resolveTag(message);
            // 【消息封装】UserActionLogMessage → UserLogMqBody → MQMessage<UserLogMqBody>
            MQMessage<UserLogMqBody> mqMessage = buildEnvelope(message);
            // 【异步投递】sendAsync() 返回 CompletableFuture，whenComplete() 回调处理结果
            // 关键点：不阻塞业务线程，日志发送失败不会影响主流程性能
            mqTemplate.sendAsync(topic, tag, mqMessage).whenComplete((result, ex) -> {
                if (ex != null) {
                    // 异步发送失败：记录完整堆栈，便于排查 MQ 连接/序列化问题
                    // 注意：此日志不会影响业务，仅用于运维排查
                    log.error("[UserLog] Async send failed, messageId=" + message.getMessageId() + ", error=" + ex, ex);
                } else if (log.isDebugEnabled()) {
                    log.info("[UserLog] Async sent: destination={}:{}, messageId={}, msgId={}", topic, tag, message.getMessageId(), result != null ? result.getMsgId() : "");
                }
            });
        } catch (Exception e) {
            // 捕获构建消息或提交异步任务时的异常（如 MQ 连接池满、序列化失败等）
            log.error("[UserLog] Failed to submit async send: " + e, e);
        }
    }

    /**
     * 延迟发送用户操作日志
     * 使用 RocketMQ 的延迟消息特性，消息在指定时间后才可被消费。
     *
     * 使用场景：
     * - 业务状态尚未最终一致，需要等待后记录
     * - 定时统计任务：延迟 5 分钟记录，确保数据完整
     * - 削峰填谷：将日志投递分散到不同时间点
     */
    @Override
    public void sendDelay(UserActionLogMessage message, long delayMillis) {
        if (message == null || message.getLogData() == null) {
            log.warn("[UserLog] Message or logData is null, skip sending");
            return;
        }
        if (delayMillis <= 0) {
            send(message);
            return;
        }
        try {
            String topic = rocketMqProperties.resolveTopic(properties.getMq().getTopic());
            String tag = resolveTag(message);
            MQMessage<UserLogMqBody> mqMessage = buildEnvelope(message);

            mqTemplate.sendDelay(topic, tag, mqMessage, delayMillis);

            if (log.isDebugEnabled()) {
                log.info("[UserLog] Sent delay message: destination={}:{}, delayMillis={}", topic, tag, delayMillis);
            }
        } catch (Exception e) {
            log.error("[UserLog] Failed to send delay message: " + e, e);
        }
    }

    /**
     * 构建 MQ 消息信封
     * 将 UserActionLogMessage 转换为 MQMessage<UserLogMqBody>，
     * 并设置消息的 messageId 和 businessKey（用于消息分区）。
     *
     * @return 封装好的 MQ 消息对象
     */
    private MQMessage<UserLogMqBody> buildEnvelope(UserActionLogMessage message) {
        // 消息体转换：UserActionLogMessage（框架层）→ UserLogMqBody（MQ 层）
        UserLogMqBody body = UserLogMqBody.from(message);
        // businessKey 用于 RocketMQ 的队列选择（同 key 的消息进同一队列，保证顺序性）
        String businessKey = resolveBusinessKey(message);
        MQMessage<UserLogMqBody> mqMessage = StringUtils.isNotBlank(businessKey) ? MQMessage.of(body, businessKey) : MQMessage.of(body);
        // 设置消息唯一ID，用于消费端去重（幂等处理）
        mqMessage.setMessageId(message.getMessageId());
        return mqMessage;
    }

    /**
     * 解析 RocketMQ 消息 Tag
     * 使用 UserActionType 的 category 作为 tag（如 "account"、"order"），
     * 消费者可通过 tag 过滤不同类型的用户操作日志。
     */
    private static String resolveTag(UserActionLogMessage message) {
        if (message.getLogData().getActionType() != null) {
            return message.getLogData().getActionType().getCategory();
        }
        return "unknown";
    }

    /**
     * 解析业务 Key（用于消息分区）
     * 使用用户编号作为 businessKey，确保同一用户的操作日志
     * 按顺序投递到同一 RocketMQ 队列，保持消息顺序性。
     */
    private static String resolveBusinessKey(UserActionLogMessage message) {
        UserActionLog logData = message.getLogData();
        if (logData != null && StringUtils.isNotBlank(logData.getUserNo())) {
            return logData.getUserNo();
        }
        return null;
    }
}
