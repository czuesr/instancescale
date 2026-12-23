package com.instancescale.rocketmq.template.transaction;

import org.apache.rocketmq.client.producer.LocalTransactionState;
import com.instancescale.rocketmq.core.message.MQMessage;

/**
 * 事务执行器接口
 * <p>
 * 业务方实现此接口，在事务消息发送成功后执行本地数据库操作（如插入订单、扣减库存等）。
 * 执行结果决定消息的最终命运：COMMIT 投递消息、ROLLBACK 丢弃消息、UNKNOWN 等待回查。
 * </p>
 *
 * <p>典型用法：
 * <pre>
 * public class OrderTransactionExecutor implements TransactionExecutor {
 *     {@literal @}Override
 *     public LocalTransactionState execute(MQMessage{@literal <}?{@literal >} message, Object arg) {
 *         try {
 *             // 执行本地事务：保存订单到数据库
 *             orderService.saveOrder(message.getBody());
 *             return State.COMMIT;  // 事务成功，提交消息
 *         } catch (Exception e) {
 *             return State.ROLLBACK;  // 事务失败，回滚消息
 *         }
 *     }
 * }
 * </pre>
 * </p>
 */
public interface TransactionExecutor {

    /**
     * 执行本地事务
     * <p>在半消息发送成功后，由 {@link TransactionListenerAdapter#executeLocalTransaction} 回调执行。</p>
     *
     * @param message 事务消息体（包含业务数据、messageId、businessKey 等）
     * @param arg     额外参数（由 sendInTransaction 时传入，可为 null）
     * @return 事务状态，决定消息的最终处理方式
     */
    LocalTransactionState execute(MQMessage<?> message, Object arg);

    /**
     * 事务状态常量定义
     * <p>封装 RocketMQ 原生事务状态，提供语义化的常量引用。</p>
     */
    interface State {
        /** 提交事务：消息将被投递给消费者消费 */
        LocalTransactionState COMMIT = LocalTransactionState.COMMIT_MESSAGE;

        /** 回滚事务：消息将被丢弃，消费者不可见 */
        LocalTransactionState ROLLBACK = LocalTransactionState.ROLLBACK_MESSAGE;

        /** 未知状态：等待 Broker 回查确认 */
        LocalTransactionState UNKNOW = LocalTransactionState.UNKNOW;
    }
}
