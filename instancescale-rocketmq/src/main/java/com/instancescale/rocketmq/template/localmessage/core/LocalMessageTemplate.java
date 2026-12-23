package com.instancescale.rocketmq.template.localmessage.core;

import tools.jackson.databind.ObjectMapper;
import com.instancescale.rocketmq.enums.LocalMessageStatusEnum;
import com.instancescale.rocketmq.template.localmessage.entity.LocalMessage;
import com.instancescale.rocketmq.template.localmessage.exception.LocalMessageException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 本地消息模板
 * <p>
 * 业务方使用此类来发送本地事务消息，实现"业务操作 + 消息保存"的原子性。
 * 基于本地消息表模式：先将消息保存到业务数据库，再由定时任务中继到 MQ。
 * </p>
 *
 * <p>使用方式：
 * <pre>
 * {@literal @}Transactional
 * public void createOrder(OrderDTO dto) {
 *     // 1. 执行业务操作
 *     orderRepository.save(order);
 *     // 2. 在同一事务内保存消息
 *     localMessageTemplate.sendInTransaction(
 *         messageId, businessKey, "ORDER_TOPIC", "CREATE",
 *         orderMessage, () -&gt; { }
 *     );
 * }
 * </pre>
 * </p>
 *
 * <p>消息状态流转：
 * <pre>
 * sendInTransaction -> PENDING -> (RelayTask) -> SENT -> (消费确认) -> COMPLETED
 *                      PENDING -> (重试耗尽) -> FAILED
 * </pre>
 * </p>
 */
@Slf4j
@RequiredArgsConstructor
public class LocalMessageTemplate {

    private final LocalMessageRepository repository;
    private final LocalMessageSerializer serializer;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<com.instancescale.rocketmq.template.localmessage.task.LocalMessageRelayTask> relayTask;

    /**
     * 在事务内保存消息并执行业务操作
     * <p>
     * 事务流程：
     * <ol>
     *   <li>构建 LocalMessage 实体并保存到数据库（PENDING 状态）</li>
     *   <li>执行业务操作（Runnable）</li>
     *   <li>业务操作成功：消息保持 PENDING 状态，等待 RelayTask 中继到 MQ</li>
     *   <li>业务操作失败：消息标记为 FAILED，事务回滚</li>
     * </ol>
     * </p>
     *
     * <p>原子性保证：
     * <ul>
     *   <li>消息保存和业务操作在同一个事务内（@Transactional）</li>
     *   <li>业务失败时抛出 LocalMessageException，触发事务回滚</li>
     *   <li>消息和业务数据要么同时提交，要么同时回滚</li>
     * </ul>
     * </p>
     *
     * <p>使用示例：
     * <pre>
     * {@literal @}Transactional
     * public void createOrder(OrderDTO dto) {
     *     orderRepository.save(order);
     *     localMessageTemplate.sendInTransaction(
     *         messageId, "ORDER_123", "ORDER_TOPIC", "CREATE",
 *         orderMessage, () -&gt; { }
 *     );
 * }
 * </pre>
     * </p>
     *
     * @param messageId      消息 ID
     * @param businessKey    业务键
     * @param topic          目标 Topic
     * @param tag            目标 Tag
     * @param messageBody    消息体对象
     * @param businessAction 业务操作
     */
    @Transactional(rollbackFor = Exception.class)
    public void sendInTransaction(String messageId, String businessKey, String topic, String tag,
                                  Object messageBody, Runnable businessAction) {
        // 1. 构建消息实体并保存到数据库
        LocalMessage message = buildMessage(messageId, businessKey, topic, tag, messageBody);
        repository.save(message);
        log.debug("[LocalMessageTemplate] 消息已入表: businessKey={}, messageId={}", businessKey, message.getMessageId());

        // 2. 执行业务操作
        try {
            businessAction.run();
            log.debug("[LocalMessageTemplate] 业务操作完成: businessKey={}", businessKey);
            scheduleRelayAfterCommit();
        } catch (Exception e) {
            log.error("[LocalMessageTemplate] 业务操作失败，需要回滚: businessKey={}", businessKey, e);
            // 业务失败时，消息标记为 FAILED，等待补偿任务处理
            message.setStatus(LocalMessageStatusEnum.FAILED);
            message.setErrorMessage("业务操作失败: " + e.getMessage());
            repository.updateByMessageId(message);
            throw new LocalMessageException("业务操作失败，消息已标记失败", e);
        }
    }

    /**
     * 简化版：只保存消息，业务操作单独处理
     * <p>
     * 适用于业务操作已在其他事务中执行的场景。
     * 此方法仅保存消息到本地消息表，不执行业务操作。
     * </p>
     *
     * <p>使用场景：
     * <ul>
     *   <li>业务操作在其他事务中已完成</li>
     *   <li>需要手动控制消息保存时机</li>
     * </ul>
     * </p>
     *
     * @param messageId   消息 ID
     * @param businessKey 业务键
     * @param topic       目标 Topic
     * @param tag         目标 Tag
     * @param messageBody 消息体对象
     * @return 保存的消息 ID
     */
    @Transactional(rollbackFor = Exception.class)
    public String saveMessage(String messageId, String businessKey, String topic, String tag, Object messageBody) {
        LocalMessage message = buildMessage(messageId, businessKey, topic, tag, messageBody);
        repository.save(message);
        log.debug("[LocalMessageTemplate] 消息已保存: businessKey={}, messageId={}", businessKey, message.getMessageId());
        scheduleRelayAfterCommit();
        return message.getMessageId();
    }

    /**
     * 事务提交后立刻中继，避免只靠 5 秒轮询。
     */
    private void scheduleRelayAfterCommit() {
        if (relayTask == null) {
            return;
        }
        Runnable relay = () -> {
            com.instancescale.rocketmq.template.localmessage.task.LocalMessageRelayTask task = relayTask.getIfAvailable();
            if (task != null) {
                task.relayPendingMessages();
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    relay.run();
                }
            });
        } else {
            relay.run();
        }
    }

    /**
     * 标记消息为已完成
     * <p>消费确认后调用，标记消息为 COMPLETED 状态。</p>
     *
     * @param messageId 业务消息 ID
     * @param topic     Topic
     */
    public void complete(String messageId, String topic) {
        repository.complete(messageId, topic);
        log.debug("[LocalMessageTemplate] 消息已完成: messageId={}, topic={}", messageId, topic);
    }

    /**
     * 标记消息为失败
     *
     * @param messageId 业务消息 ID
     * @param topic     Topic
     * @param reason    失败原因
     */
    public void fail(String messageId, String topic, String reason) {
        repository.fail(messageId, topic, reason);
        log.debug("[LocalMessageTemplate] 消息已失败: messageId={}, topic={}", messageId, topic);
    }

    /**
     * 构建本地消息实体
     * <p>
     * 将消息体序列化为 JSON，并设置默认值（PENDING 状态、重试次数为 0）。
     * 序列化失败时抛出 LocalMessageException。
     * </p>
     *
     * <p>默认值：
     * <ul>
     *   <li>status - PENDING（待发送）</li>
     *   <li>retryCount - 0（未重试）</li>
     *   <li>maxRetries - 3（最大重试次数）</li>
     * </ul>
     * </p>
     *
     * @param messageId   消息 ID
     * @param businessKey 业务键
     * @param topic       目标 Topic
     * @param tag         目标 Tag
     * @param body        消息体对象
     * @return 本地消息实体
     * @throws LocalMessageException 序列化失败时抛出
     */
    private LocalMessage buildMessage(String messageId, String businessKey, String topic, String tag, Object body) {
        try {
            String bodyJson = serializer.serialize(body);
            return LocalMessage.builder()
                    .messageId(messageId)
                    .businessKey(businessKey)
                    .messageBody(bodyJson)
                    .bodyClassName(body.getClass().getName())
                    .topic(topic)
                    .tag(tag)
                    .status(LocalMessageStatusEnum.PENDING)
                    .retryCount(0)
                    .maxRetries(3)
                    .build();
        } catch (Exception e) {
            throw new LocalMessageException("序列化消息体失败", e);
        }
    }
}
