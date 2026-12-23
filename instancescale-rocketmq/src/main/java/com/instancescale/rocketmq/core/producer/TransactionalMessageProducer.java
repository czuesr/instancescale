package com.instancescale.rocketmq.core.producer;

import com.instancescale.rocketmq.core.message.MQMessage;
import com.instancescale.rocketmq.core.message.MQSendResult;
import com.instancescale.rocketmq.template.transaction.TransactionExecutor;

/**
 * 事务消息生产者接口
 * <p>
 * 定义事务消息发送的契约，由 {@link DefaultTransactionalMessageProducer} 实现。
 * 事务消息流程：半消息 -> 本地事务执行 -> COMMIT/ROLLBACK -> 回查确认。
 * </p>
 */
public interface TransactionalMessageProducer {

    /**
     * 发送事务消息（带额外参数）
     *
     * @param topic    目标 Topic
     * @param message  MQ 消息对象
     * @param executor 本地事务执行器
     * @param arg      额外参数（传递给 executor）
     * @param <T>      消息体类型
     * @return 发送结果
     */
    <T> MQSendResult sendInTransaction(String topic, MQMessage<T> message,
                                       TransactionExecutor executor, Object arg);

    /** 发送事务消息（带 tag 和额外参数） */
    <T> MQSendResult sendInTransaction(String topic, String tag, MQMessage<T> message,
                                       TransactionExecutor executor, Object arg);

    /**
     * 发送事务消息（无额外参数）
     * <p>默认 arg 为 null，简化调用。</p>
     */
    default <T> MQSendResult sendInTransaction(String topic, MQMessage<T> message,
                                               TransactionExecutor executor) {
        return sendInTransaction(topic, message, executor, null);
    }
}