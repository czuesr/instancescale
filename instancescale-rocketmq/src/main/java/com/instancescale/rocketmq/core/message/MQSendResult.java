package com.instancescale.rocketmq.core.message;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;

/**
 * MQ 发送结果封装
 * <p>
 * 封装消息发送结果，包含成功状态、消息 ID、Broker 消息 ID、队列信息等。
 * 提供工厂方法从 RocketMQ 原生 SendResult 转换，以及构建失败结果的便捷方法。
 * </p>
 *
 * <p>字段说明：
 * <ul>
 *   <li>success - 发送是否成功（基于 SendStatus.SEND_OK 判断）</li>
 *   <li>msgId - Broker 分配的消息 ID（由 RocketMQ 自动分配，全局唯一）</li>
 *   <li>messageId - 业务消息 ID（在 MQMessage 中生成的 UUID，用于业务层关联）</li>
 *   <li>sendStatus - RocketMQ 原生发送状态（SEND_OK/SEND_FLUSH_TIMEOUT/SEND_SLAVE_NOT_AVAILABLE）</li>
 *   <li>topic - 消息投递的 Topic（Broker 端实际写入的 Topic）</li>
 *   <li>queueId - 消息投递的队列 ID（RocketMQ 按 Topic 分多个队列，提高并发能力）</li>
 *   <li>queueOffset - 消息在队列中的偏移量（用于消息回溯和定位）</li>
 *   <li>errorMessage - 失败时的错误信息（用于问题排查）</li>
 * </ul>
 * </p>
 *
 * <p>使用场景：
 * <ul>
 *   <li>同步发送后检查 success 字段判断是否成功</li>
 *   <li>异步发送回调中获取发送结果</li>
 *   <li>事务消息发送后检查本地事务状态</li>
 *   <li>批量发送后收集所有结果</li>
 * </ul>
 * </p>
 *
 * <p>注意事项：
 * <ul>
 *   <li>即使 sendStatus == SEND_OK，也不代表消息已被消费者消费，仅代表 Broker 已接收</li>
 *   <li>msgId 和 messageId 是两个不同的 ID：msgId 由 Broker 分配，messageId 由业务方生成</li>
 * </ul>
 * </p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MQSendResult {
    /** 发送是否成功（true 表示 Broker 已接收消息） */
    private boolean success;
    /** Broker 分配的消息 ID（由 RocketMQ 自动分配，全局唯一） */
    private String msgId;
    /** 业务消息 ID（在 MQMessage 中生成的 UUID，用于业务层关联和幂等检查） */
    private String messageId;
    /** RocketMQ 原生发送状态（SEND_OK/SEND_FLUSH_TIMEOUT/SEND_SLAVE_NOT_AVAILABLE） */
    private SendStatus sendStatus;
    /** 消息投递的 Topic（Broker 端实际写入的 Topic） */
    private String topic;
    /** 消息投递的队列 ID（RocketMQ 按 Topic 分多个队列，提高并发能力） */
    private int queueId;
    /** 消息在队列中的偏移量（用于消息回溯和定位） */
    private long queueOffset;
    /** 失败时的错误信息（用于问题排查和日志记录） */
    private String errorMessage;

    /**
     * 从 RocketMQ 原生 SendResult 构建发送结果
     * <p>工厂方法，将 RocketMQ 原生的 SendResult 转换为框架统一的 MQSendResult。</p>
     *
     * <p>转换逻辑：
     * <ul>
     *   <li>success = (sendStatus == SEND_OK) - 仅 SEND_OK 视为成功</li>
     *   <li>从 SendResult 中提取 msgId、topic、queueId、queueOffset</li>
     *   <li>messageId 由调用方传入（来自 MQMessage.getMessageId()）</li>
     * </ul>
     * </p>
     *
     * @param sendResult 原生发送结果
     * @param messageId  业务消息 ID
     * @return MQSendResult 实例
     */
    public static MQSendResult from(SendResult sendResult, String messageId) {
        return MQSendResult.builder()
                .success(sendResult.getSendStatus() == SendStatus.SEND_OK)
                .msgId(sendResult.getMsgId())
                .messageId(messageId)
                .sendStatus(sendResult.getSendStatus())
                .topic(sendResult.getMessageQueue().getTopic())
                .queueId(sendResult.getMessageQueue().getQueueId())
                .queueOffset(sendResult.getQueueOffset())
                .build();
    }

    /**
     * 构建失败的发送结果
     * <p>用于消息发送失败时快速构建失败结果对象。</p>
     *
     * <p>失败结果特点：
     * <ul>
     *   <li>success = false</li>
     *   <li>msgId、sendStatus、topic、queueId、queueOffset 均为 null/0（未成功发送）</li>
     *   <li>errorMessage 记录失败原因</li>
     * </ul>
     * </p>
     *
     * @param messageId    业务消息 ID
     * @param errorMessage 错误信息
     * @return 失败的 MQSendResult 实例
     */
    public static MQSendResult fail(String messageId, String errorMessage) {
        return MQSendResult.builder()
                .success(false)
                .messageId(messageId)
                .errorMessage(errorMessage)
                .build();
    }
}
