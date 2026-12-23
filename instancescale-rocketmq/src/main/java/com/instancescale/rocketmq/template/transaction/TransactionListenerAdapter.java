package com.instancescale.rocketmq.template.transaction;

import tools.jackson.databind.ObjectMapper;
import com.instancescale.rocketmq.core.message.MQMessage;
import com.instancescale.rocketmq.core.producer.DefaultTransactionalMessageProducer;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.LocalTransactionState;
import org.apache.rocketmq.spring.annotation.RocketMQTransactionListener;
import org.apache.rocketmq.spring.core.RocketMQLocalTransactionListener;
import org.apache.rocketmq.spring.core.RocketMQLocalTransactionState;
import org.springframework.messaging.Message;

import java.util.List;

/**
 * RocketMQ 事务消息监听器适配器
 * <p>
 * 实现 RocketMQLocalTransactionListener 接口，负责事务消息的两个关键回调：
 * <ol>
 *   <li>{@link #executeLocalTransaction}: 半消息发送成功后，Broker 回调此方法执行本地事务</li>
 *   <li>{@link #checkLocalTransaction}: 本地事务状态未知时，Broker 定期回查此方法确认事务最终状态</li>
 * </ol>
 * </p>
 *
 * <p>事务消息完整流程：
 * <pre>
 * 生产者 --[半消息]--> Broker
 * Broker --[半消息]--> 生产者(回调 executeLocalTransaction)
 * 生产者 --[COMMIT/ROLLBACK]--> Broker
 * 若状态为 UNKNOWN，Broker 定期 --[回查]--> 生产者(回调 checkLocalTransaction)
 * </pre>
 * </p>
 *
 * <p>设计要点：
 * <ul>
 *   <li>通过 ThreadLocal 传递事务上下文（TransactionContext），在 executeLocalTransaction 回调时获取</li>
 *   <li>支持按 topic 查找对应的 TransactionChecker，未找到则返回 UNKNOWN</li>
 *   <li>异常时统一回滚或返回 UNKNOWN，避免消息丢失</li>
 * </ul>
 * </p>
 */
@Slf4j
@AllArgsConstructor
@RocketMQTransactionListener
public class TransactionListenerAdapter implements RocketMQLocalTransactionListener {
    private final ObjectMapper objectMapper;
    /** 所有注册的事务检查器列表，按 topic 分发回查请求 */
    private final List<TransactionChecker> checkers;

    /**
     * 根据 topic 查找匹配的事务检查器
     * <p>查找策略：优先精确匹配 topic，其次匹配 topic 为 null 的通用检查器。</p>
     *
     * @param topic 消息 Topic
     * @return 匹配的 TransactionChecker，未找到返回 null
     */
    private TransactionChecker findChecker(String topic) {
        if (checkers == null || checkers.isEmpty()) {
            return null;
        }
        // 第一轮：精确匹配 topic
        for (TransactionChecker checker : checkers) {
            if (topic != null && topic.equals(checker.getTopic())) {
                return checker;
            }
        }
        // 第二轮：匹配通用检查器（topic 为 null 的兜底）
        for (TransactionChecker checker : checkers) {
            if (checker.getTopic() == null) {
                return checker;
            }
        }
        return null;
    }

    /**
     * 将 RocketMQ 原生的 LocalTransactionState 转换为 Spring 封装的 RocketMQLocalTransactionState
     *
     * @param state RocketMQ 原生事务状态
     * @return Spring 封装的事务状态
     */
    private RocketMQLocalTransactionState convertState(LocalTransactionState state) {
        return switch (state) {
            case COMMIT_MESSAGE -> RocketMQLocalTransactionState.COMMIT;
            case ROLLBACK_MESSAGE -> RocketMQLocalTransactionState.ROLLBACK;
            case UNKNOW -> RocketMQLocalTransactionState.UNKNOWN;
        };
    }

    /**
     * 执行本地事务（Broker 回调）
     * <p>
     * 半消息发送成功后，RocketMQ Broker 会回调此方法。此时半消息对消费者不可见，
     * 必须等待本地事务执行完毕并返回 COMMIT 后，消息才会被投递。
     * </p>
     *
     * <p>事务上下文通过 ThreadLocal 从 {@link DefaultTransactionalMessageProducer} 传递，
     * 包含消息体、事务执行器和额外参数。</p>
     *
     * @param msg Spring Message 对象（由半消息转换而来）
     * @param o   额外参数（在 sendInTransaction 时传入）
     * @return 事务状态：COMMIT（提交消息）、ROLLBACK（回滚消息）、UNKNOWN（待回查）
     */
    @Override
    public RocketMQLocalTransactionState executeLocalTransaction(Message msg, Object o) {
        try {
            // 从 ThreadLocal 获取事务上下文（在发送事务消息时已设置）
            DefaultTransactionalMessageProducer.TransactionContext context = DefaultTransactionalMessageProducer.getCurrentContext();
            if (context == null) {
                log.error("[MQ-TX] 事务上下文为空");
                return RocketMQLocalTransactionState.ROLLBACK;
            }

            MQMessage<?> message = context.message();
            TransactionExecutor executor = context.executor();
            Object executorArg = context.arg();
            log.info("[MQ-TX] 执行本地事务: messageId={}, message={}", message.getMessageId(), message);
            // 调用业务方实现的事务执行器，执行本地数据库操作
            LocalTransactionState state = executor.execute(message, executorArg);
            log.info("[MQ-TX] 本地事务执行结果: messageId={}, state={}", message.getMessageId(), state);
            return convertState(state);
        } catch (Exception e) {
            // 本地事务异常时回滚，避免消息泄漏
            log.error("[MQ-TX] 本地事务执行异常: " + e, e);
            return RocketMQLocalTransactionState.ROLLBACK;
        }
    }

    /**
     * 事务状态回查（Broker 回调）
     * <p>
     * 当 Broker 未收到本地事务的最终状态（如网络抖动导致 COMMIT/ROLLBACK 丢失），
     * 会定期调用此方法进行状态回查。回查次数由 Broker 配置决定。
     * </p>
     *
     * <p>回查流程：
     * <ol>
     *   <li>反序列化消息体获取 MQMessage</li>
     *   <li>根据 topic 查找对应的 TransactionChecker</li>
     *   <li>调用 checker.check() 获取最终事务状态</li>
     * </ol>
     * </p>
     *
     * @param msg Spring Message 对象
     * @return 事务状态：COMMIT/ROLLBACK/UNKNOWN
     */
    @Override
    public RocketMQLocalTransactionState checkLocalTransaction(Message msg) {
        try {
            // 反序列化消息体，获取原始 MQMessage
            String payload = new String((byte[]) msg.getPayload());
            MQMessage<?> message = objectMapper.readValue(payload, MQMessage.class);
            String topic = (String) msg.getHeaders().get("rocketmq_TOPIC");
            log.info("[MQ-TX] 事务状态回查: messageId={}, topic={}", message.getMessageId(), topic);

            // 根据 topic 查找事务检查器
            TransactionChecker checker = findChecker(topic);
            if (checker == null) {
                // 未找到检查器时返回 UNKNOWN，避免消息丢失；Broker 会继续回查
                log.warn("[MQ-TX] 未找到事务检查器: topic={}", topic);
                return RocketMQLocalTransactionState.UNKNOWN;
            }
            // 调用业务方实现的事务检查器，确认事务最终状态
            LocalTransactionState state = checker.check(message);
            log.info("[MQ-TX] 事务状态回查结果: messageId={}, state={}", message.getMessageId(), state);
            return convertState(state);
        } catch (Exception e) {
            // 回查异常时返回 UNKNOWN，等待下次回查
            log.error("[MQ-TX] 事务状态回查异常: " + e, e);
            return RocketMQLocalTransactionState.UNKNOWN;
        }
    }
}