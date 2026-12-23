package com.instancescale.rocketmq.template;

import com.instancescale.rocketmq.core.message.MQMessage;
import com.instancescale.rocketmq.core.message.MQMessageBuilder;
import com.instancescale.rocketmq.core.message.MQSendResult;
import com.instancescale.rocketmq.core.producer.*;
import com.instancescale.rocketmq.template.transaction.TransactionExecutor;
import lombok.RequiredArgsConstructor;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * MQ 消息模板（统一入口）
 * <p>
 * 封装所有消息发送模式的门面类，提供统一的消息发送 API。
 * 业务方通过注入此模板即可完成所有 MQ 操作，无需直接接触底层 Producer。
 * </p>
 *
 * <p>支持的发送模式：
 * <ul>
 *   <li>{@link #send} - 同步发送（阻塞等待 Broker 响应）</li>
 *   <li>{@link #sendAsync} - 异步发送（CompletableFuture）</li>
 *   <li>{@link #sendOneway} - 单向发送（不等待响应，适用于日志收集等场景）</li>
 *   <li>{@link #sendOrderly} - 顺序发送（保证同一 hashKey 的消息投递到同一队列）</li>
 *   <li>{@link #sendDelay} - 延迟发送（指定延迟时间后投递）</li>
 *   <li>{@link #sendInTransaction} - 事务消息（半消息 + 本地事务）</li>
 *   <li>{@link #sendBatch} - 批量发送（一次发送多条消息）</li>
 * </ul>
 * </p>
 *
 * <p>内部委托给三个 Producer：
 * <ul>
 *   <li>MessageProducer - 普通消息、异步、单向、顺序、延迟</li>
 *   <li>TransactionalMessageProducer - 事务消息</li>
 *   <li>BatchMessageProducer - 批量消息</li>
 * </ul>
 * </p>
 */
@RequiredArgsConstructor
public class MQTemplate {

    private final MessageProducer messageProducer;
    private final TransactionalMessageProducer transactionalMessageProducer;
    private final BatchMessageProducer batchMessageProducer;

    // ==================== 同步发送 ====================

    /**
     * 同步发送消息（无 tag）
     *
     * @param topic 目标 Topic
     * @param body  消息体
     * @param <T>   消息体类型
     * @return 发送结果
     */
    public <T> MQSendResult send(String topic, T body) {
        return messageProducer.send(topic, MQMessage.of(body));
    }

    /** 同步发送消息（带 MQMessage） */
    public <T> MQSendResult send(String topic, MQMessage<T> message) {
        return messageProducer.send(topic, message);
    }

    /** 同步发送消息（带 tag） */
    public <T> MQSendResult send(String topic, String tag, T body) {
        return messageProducer.send(topic, tag, MQMessage.of(body));
    }

    /** 同步发送消息（带 tag 和 MQMessage） */
    public <T> MQSendResult send(String topic, String tag, MQMessage<T> message) {
        return messageProducer.send(topic, tag, message);
    }

    /** 同步发送消息（带 businessKey，用于幂等和回查） */
    public <T> MQSendResult send(String topic, T body, String businessKey) {
        return messageProducer.send(topic, MQMessage.of(body, businessKey));
    }

    // ==================== 异步发送 ====================

    /** 异步发送消息（返回 CompletableFuture） */
    public <T> CompletableFuture<MQSendResult> sendAsync(String topic, T body) {
        return messageProducer.sendAsync(topic, MQMessage.of(body));
    }

    /** 异步发送消息（带 MQMessage） */
    public <T> CompletableFuture<MQSendResult> sendAsync(String topic, MQMessage<T> message) {
        return messageProducer.sendAsync(topic, message);
    }

    /** 异步发送消息（带 tag） */
    public <T> CompletableFuture<MQSendResult> sendAsync(String topic, String tag, T body) {
        return messageProducer.sendAsync(topic, tag, MQMessage.of(body));
    }

    /** 异步发送消息（带 tag 和 MQMessage） */
    public <T> CompletableFuture<MQSendResult> sendAsync(String topic, String tag, MQMessage<T> message) {
        return messageProducer.sendAsync(topic, tag, message);
    }

    // ==================== 单向发送 ====================

    /** 单向发送消息（无响应，适用于日志/监控等场景） */
    public <T> void sendOneway(String topic, T body) {
        messageProducer.sendOneway(topic, MQMessage.of(body));
    }

    /** 单向发送消息（带 MQMessage） */
    public <T> void sendOneway(String topic, MQMessage<T> message) {
        messageProducer.sendOneway(topic, message);
    }

    /** 单向发送消息（带 tag） */
    public <T> void sendOneway(String topic, String tag, T body) {
        messageProducer.sendOneway(topic, tag, MQMessage.of(body));
    }

    // ==================== 顺序发送 ====================

    /** 顺序发送消息（保证同一 hashKey 的消息投递到同一队列） */
    public <T> MQSendResult sendOrderly(String topic, T body, String hashKey) {
        return messageProducer.sendOrderly(topic, MQMessage.of(body), hashKey);
    }

    /** 顺序发送消息（带 MQMessage） */
    public <T> MQSendResult sendOrderly(String topic, MQMessage<T> message, String hashKey) {
        return messageProducer.sendOrderly(topic, message, hashKey);
    }

    /** 顺序发送消息（带 tag） */
    public <T> MQSendResult sendOrderly(String topic, String tag, T body, String hashKey) {
        return messageProducer.sendOrderly(topic, tag, MQMessage.of(body), hashKey);
    }

    // ==================== 延迟发送 ====================

    /** 延迟发送消息（指定延迟时间后投递） */
    public <T> MQSendResult sendDelay(String topic, T body, long delayMillis) {
        return messageProducer.sendDelay(topic, MQMessage.of(body), delayMillis);
    }

    /** 延迟发送消息（带 MQMessage） */
    public <T> MQSendResult sendDelay(String topic, MQMessage<T> message, long delayMillis) {
        return messageProducer.sendDelay(topic, message, delayMillis);
    }

    /** 延迟发送消息（带 tag） */
    public <T> MQSendResult sendDelay(String topic, String tag, T body, long delayMillis) {
        return messageProducer.sendDelay(topic, tag, MQMessage.of(body), delayMillis);
    }

    // ==================== 事务消息 ====================

    /** 发送事务消息（无 arg） */
    public <T> MQSendResult sendInTransaction(String topic, T body, TransactionExecutor executor) {
        return transactionalMessageProducer.sendInTransaction(topic, MQMessage.of(body), executor);
    }

    /** 发送事务消息（带 MQMessage） */
    public <T> MQSendResult sendInTransaction(String topic, MQMessage<T> message, TransactionExecutor executor) {
        return transactionalMessageProducer.sendInTransaction(topic, message, executor);
    }

    /** 发送事务消息（带 arg，传递给 TransactionExecutor） */
    public <T> MQSendResult sendInTransaction(String topic, MQMessage<T> message,
                                              TransactionExecutor executor, Object arg) {
        return transactionalMessageProducer.sendInTransaction(topic, message, executor, arg);
    }

    /** 发送事务消息（带 tag 和 arg） */
    public <T> MQSendResult sendInTransaction(String topic, String tag, MQMessage<T> message,
                                              TransactionExecutor executor, Object arg) {
        return transactionalMessageProducer.sendInTransaction(topic, tag, message, executor, arg);
    }

    // ==================== 批量发送 ====================

    /** 批量发送消息（无 tag） */
    public <T> List<MQSendResult> sendBatch(String topic, Collection<MQMessage<T>> messages) {
        return batchMessageProducer.sendBatch(topic, messages);
    }

    /** 批量发送消息（带 tag） */
    public <T> List<MQSendResult> sendBatch(String topic, String tag, Collection<MQMessage<T>> messages) {
        return batchMessageProducer.sendBatch(topic, tag, messages);
    }
}
