package com.instancescale.rocketmq.template.transaction;

import org.apache.rocketmq.client.producer.LocalTransactionState;
import com.instancescale.rocketmq.core.message.MQMessage;

/**
 * 事务状态检查器接口
 * <p>
 * 当 Broker 回查事务状态时，由 {@link TransactionListenerAdapter} 调用此接口的实现。
 * 业务方需根据消息内容查询数据库等方式确认本地事务是否已提交。
 * </p>
 *
 * <p>回查场景：
 * <ul>
 *   <li>网络抖动导致 COMMIT/ROLLBACK 响应丢失</li>
 *   <li>生产者进程重启后未完成的事务</li>
 *   <li>Broker 端事务状态不确定</li>
 * </ul>
 * </p>
 *
 * <p>实现示例：
 * <pre>
 * public class OrderTransactionChecker implements TransactionChecker {
 *     {@literal @}Override
 *     public LocalTransactionState check(MQMessage{@literal <}?{@literal >} message) {
 *         // 根据 messageId 查询订单状态
 *         Order order = orderService.findByMessageId(message.getMessageId());
 *         if (order != null && order.isPaid()) {
 *             return LocalTransactionState.COMMIT_MESSAGE;  // 事务已提交
 *         }
 *         return LocalTransactionState.UNKNOW;  // 状态不确定，等待下次回查
 *     }
 *
 *     {@literal @}Override
 *     public String getTopic() {
 *         return "ORDER_TOPIC";  // 仅负责此 Topic 的回查
 *     }
 * }
 * </pre>
 * </p>
 */
public interface TransactionChecker {

    /**
     * 检查本地事务的最终状态
     * <p>由 Broker 回查时调用，业务方需根据消息内容确认事务是否已提交。</p>
     *
     * @param message 事务消息体
     * @return 事务状态：COMMIT（已提交）、ROLLBACK（已回滚）、UNKNOWN（状态未知，等待下次回查）
     */
    LocalTransactionState check(MQMessage<?> message);

    /**
     * 获取此检查器负责的 Topic
     * <p>
     * 返回具体的 Topic 名称时，仅处理该 Topic 的回查请求。
     * 返回 null 表示处理所有 Topic（作为兜底，不推荐）。
     * </p>
     *
     * @return Topic 名称，或 null 表示处理所有 Topic
     */
    default String getTopic() {
        return null;
    }
}
