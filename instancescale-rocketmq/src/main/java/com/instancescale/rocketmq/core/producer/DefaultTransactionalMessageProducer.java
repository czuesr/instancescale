package com.instancescale.rocketmq.core.producer;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.instancescale.model.exception.InstanceScaleException;
import com.instancescale.rocketmq.core.message.MQMessage;
import com.instancescale.rocketmq.core.message.MQMessageThreadContextFiller;
import com.instancescale.rocketmq.core.message.MQSendResult;
import com.instancescale.rocketmq.errorcode.MqErrorCode;
import com.instancescale.rocketmq.template.transaction.TransactionChecker;
import com.instancescale.rocketmq.template.transaction.TransactionExecutor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.LocalTransactionState;
import org.apache.rocketmq.client.producer.TransactionSendResult;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 默认事务消息生产者实现
 * <p>
 * 实现 {@link TransactionalMessageProducer} 接口，提供事务消息发送的完整生命周期管理。
 * 事务消息流程：半消息 -> 本地事务执行 -> COMMIT/ROLLBACK -> 回查确认。
 * </p>
 *
 * <p>事务消息完整流程：
 * <pre>
 * 1. 生产者发送半消息（Half Message）到 Broker
 *    -> Broker 存储消息但不投递给消费者
 *    -> 回调 executeLocalTransaction() 执行本地事务
 *
 * 2. 本地事务执行：
 *    -> 从 ThreadLocal 获取 TransactionContext（包含消息体、执行器、参数）
 *    -> 调用 TransactionExecutor.execute() 执行业务操作
 *    -> 返回 COMMIT/ROLLBACK/UNKNOWN
 *
 * 3. COMMIT -> 消息投递给消费者
 *    ROLLBACK -> 消息丢弃
 *    UNKNOWN -> Broker 定期回查 checkLocalTransaction()
 *
 * 4. 回查机制：
 *    -> Broker 定期调用 checkLocalTransaction()
 *    -> 根据 topic 查找对应的 TransactionChecker
 *    -> 调用 checker.check() 确认事务最终状态
 * </pre>
 * </p>
 *
 * <p>上下文传递机制：
 * 通过 ThreadLocal 传递 TransactionContext（包含 MQMessage、TransactionExecutor、arg），
 * 在 executeLocalTransaction 回调时获取。这是因为在 RocketMQ 的事务消息流程中，
 * 半消息发送和本地事务执行是在不同线程中进行的，需要通过 ThreadLocal 传递上下文。
 * </p>
 *
 * <p>设计要点：
 * <ul>
 *   <li>使用 ThreadLocal 传递事务上下文，确保 executeLocalTransaction 能获取到正确的上下文</li>
 *   <li>通过 ConcurrentHashMap 注册 TransactionChecker，按 topic 分发回查请求</li>
 *   <li>序列化失败时统一抛出 InstanceScaleException（SERIALIZE_FAILED）</li>
 *   <li>发送失败时统一抛出 InstanceScaleException（TRANSACTION_FAILED）</li>
 * </ul>
 * </p>
 */
@Slf4j
@RequiredArgsConstructor
public class DefaultTransactionalMessageProducer implements TransactionalMessageProducer {

    /** RocketMQ 模板，用于发送事务消息 */
    private final RocketMQTemplate rocketMQTemplate;
    /** Jackson 对象映射器，用于消息体 JSON 序列化 */
    private final ObjectMapper objectMapper;
    /** 事务检查器注册表（按 topic 分发回查请求） */
    private final Map<String, TransactionChecker> checkerMap = new ConcurrentHashMap<>();
    /** 线程本地变量，用于在半消息发送和本地事务执行之间传递上下文 */
    private static final ThreadLocal<TransactionContext> TRANSACTION_CONTEXT = new ThreadLocal<>();

    /**
     * 构造方法
     * <p>初始化生产者并注册所有 TransactionChecker 到 checkerMap。</p>
     *
     * <p>注册策略：
     * <ul>
     *   <li>仅注册 getTopic() 返回非 null 的 checker（精确匹配 topic）</li>
     *   <li>getTopic() 返回 null 的 checker 作为兜底，在 checkLocalTransaction 中查找</li>
     *   <li>同一 topic 只能注册一个 checker（后注册的覆盖先注册的）</li>
     * </ul>
     * </p>
     *
     * @param rocketMQTemplate RocketMQ 模板
     * @param objectMapper     Jackson 对象映射器
     * @param checkers         所有注册的事务检查器列表
     */
    public DefaultTransactionalMessageProducer(RocketMQTemplate rocketMQTemplate,
                                               ObjectMapper objectMapper,
                                               List<TransactionChecker> checkers) {
        this.rocketMQTemplate = rocketMQTemplate;
        this.objectMapper = objectMapper;
        if (checkers != null) {
            for (TransactionChecker checker : checkers) {
                String topic = checker.getTopic();
                if (topic != null) {
                    checkerMap.put(topic, checker);
                    log.info("[MQ] 注册事务检查器：topic={}, checker={}", topic, checker.getClass().getSimpleName());
                }
            }
        }
    }

    @Override
    public <T> MQSendResult sendInTransaction(String topic, MQMessage<T> message,
                                              TransactionExecutor executor, Object arg) {
        return sendInTransaction(topic, null, message, executor, arg);
    }

    /**
     * 发送事务消息（带 tag 和额外参数）
     * <p>完整的事务消息发送流程：构建 destination -> 序列化 -> 设置上下文 -> 发送。</p>
     *
     * <p>发送流程：
     * <ol>
     *   <li>构建 destination（topic:tag 格式）</li>
     *   <li>调用 buildSpringMessage() 序列化消息体并填充线程上下文</li>
     *   <li>将 TransactionContext 设置到 ThreadLocal（供 executeLocalTransaction 回调使用）</li>
     *   <li>调用 rocketMQTemplate.sendMessageInTransaction() 发送半消息</li>
     *   <li>Broker 回调 executeLocalTransaction() 执行本地事务</li>
     *   <li>finally 块中移除 ThreadLocal（避免内存泄漏）</li>
     * </ol>
     * </p>
     *
     * <p>上下文传递机制：
     * 通过 ThreadLocal 传递 TransactionContext（包含 MQMessage、TransactionExecutor、arg），
     * 在 executeLocalTransaction 回调时获取。这是因为半消息发送和本地事务执行
     * 可能在不同线程中进行，需要通过 ThreadLocal 传递上下文。
     * </p>
     *
     * @param topic    目标 Topic
     * @param tag      消息 Tag（可为 null）
     * @param message  MQ 消息对象
     * @param executor 本地事务执行器
     * @param arg      额外参数（传递给 executor）
     * @param <T>      消息体类型
     * @return 发送结果（包含本地事务状态）
     * @throws InstanceScaleException 发送失败或序列化失败时抛出
     */
    @Override
    public <T> MQSendResult sendInTransaction(String topic, String tag, MQMessage<T> message,
                                              TransactionExecutor executor, Object arg) {
        String destination = buildDestination(topic, tag);
        try {
            Message<String> springMessage = buildSpringMessage(message);
            log.info("[MQ] 发送事务消息：destination={}, messageId={}", destination, message.getMessageId());
            TRANSACTION_CONTEXT.set(new TransactionContext(message, executor, arg));
            try {
                TransactionSendResult sendResult = rocketMQTemplate.sendMessageInTransaction(
                        destination,
                        springMessage,
                        arg
                );
                MQSendResult result = MQSendResult.builder()
                        .success(sendResult.getLocalTransactionState() == LocalTransactionState.COMMIT_MESSAGE)
                        .msgId(sendResult.getMsgId())
                        .messageId(message.getMessageId())
                        .sendStatus(sendResult.getSendStatus())
                        .topic(sendResult.getMessageQueue().getTopic())
                        .queueId(sendResult.getMessageQueue().getQueueId())
                        .queueOffset(sendResult.getQueueOffset())
                        .build();

                log.info("[MQ] 事务消息发送完成：destination={}, messageId={}, transactionState={}",
                        destination, message.getMessageId(), sendResult.getLocalTransactionState());

                return result;
            } finally {
                TRANSACTION_CONTEXT.remove();
            }
        } catch (Exception e) {
            log.error("[MQ] 事务消息发送失败：destination=" + destination + ", messageId=" + message.getMessageId() + ", error=" + e, e);
            throw new InstanceScaleException(MqErrorCode.TRANSACTION_FAILED, "事务消息发送失败：" + e.getMessage(), e);
        }
    }

    /**
     * 获取当前线程的事务上下文
     * <p>由 {@link TransactionListenerAdapter#executeLocalTransaction} 调用，
     * 在本地事务执行时获取消息体、执行器和参数。</p>
     *
     * @return 事务上下文，未设置时返回 null
     */
    public static TransactionContext getCurrentContext() {
        return TRANSACTION_CONTEXT.get();
    }

    /**
     * 根据 topic 获取事务检查器
     * <p>用于事务状态回查时，根据 topic 查找对应的 TransactionChecker。</p>
     *
     * @param topic 消息 Topic
     * @return 对应的 TransactionChecker，未找到返回 null
     */
    public TransactionChecker getChecker(String topic) {
        return checkerMap.get(topic);
    }

    /**
     * 构建目标地址
     * <p>格式：topic 或 topic:tag（当 tag 不为空时）。</p>
     *
     * @param topic Topic 名称
     * @param tag   Tag（可为 null）
     * @return 目标地址字符串
     */
    private String buildDestination(String topic, String tag) {
        if (StringUtils.hasText(tag)) {
            return topic + ":" + tag;
        }
        return topic;
    }

    /**
     * 构建 Spring Message 对象
     * <p>
     * 将 MQMessage 序列化为 JSON 字符串，包装为 Spring Message。
     * 序列化前自动填充线程上下文（UserContext/AdminContext）。
     * </p>
     *
     * <p>序列化流程：
     * <ol>
     *   <li>调用 MQMessageThreadContextFiller.fillIfAbsent() 填充线程上下文</li>
     *   <li>通过 Jackson ObjectMapper 将 MQMessage 序列化为 JSON 字符串</li>
     *   <li>设置 RocketMQ 消息头：KEYS（业务键）、messageId（业务消息 ID）</li>
     * </ol>
     * </p>
     *
     * @param message MQ 消息对象
     * @param <T>     消息体类型
     * @return Spring Message 对象（payload 为 JSON 字符串）
     * @throws InstanceScaleException 序列化失败时抛出
     */
    private <T> Message<String> buildSpringMessage(MQMessage<T> message) {
        MQMessageThreadContextFiller.fillIfAbsent(message);
        try {
            String payload = objectMapper.writeValueAsString(message);
            return MessageBuilder.withPayload(payload)
                    .setHeader("KEYS", message.getBusinessKey())
                    .setHeader("messageId", message.getMessageId())
                    .build();
        } catch (JacksonException e) {
            throw new InstanceScaleException(MqErrorCode.SERIALIZE_FAILED, "消息序列化失败", e);
        }
    }

    /**
     * 事务上下文记录
     * <p>
     * 封装事务消息发送所需的全部上下文信息，通过 ThreadLocal 在
     * 半消息发送和本地事务执行之间传递。
     * </p>
     *
     * <p>包含字段：
     * <ul>
     *   <li>message - MQ 消息对象（包含业务数据和元数据）</li>
     *   <li>executor - 事务执行器（执行本地数据库操作）</li>
     *   <li>arg - 额外参数（传递给 executor）</li>
     * </ul>
     * </p>
     *
     * @param message  MQ 消息对象
     * @param executor 事务执行器
     * @param arg      额外参数
     */
    public record TransactionContext(MQMessage<?> message, TransactionExecutor executor, Object arg) {
    }
}