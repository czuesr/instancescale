package com.instancescale.rocketmq.template.transaction;

/**
 * 事务消息发送规格（值对象）
 * <p>
 * 封装发送事务消息所需的全部参数，使用 Java Record 实现不可变性。
 * 用于 {@link TransactionalContextMqSender} 的 send 方法，简化参数传递。
 * </p>
 *
 * <p>Record 字段说明：
 * <ul>
 *   <li>topic - 目标 Topic（RocketMQ 消息投递目标）</li>
 *   <li>tag - 消息 Tag（用于消息过滤，可为 null）</li>
 *   <li>businessKey - 业务键（用于消息去重和事务回查）</li>
 *   <li>executor - 事务执行器（执行本地数据库操作的回调）</li>
 *   <li>failUreDetailWhenNotCommitted - 事务未提交时的失败详情（可为 null，使用默认错误信息）</li>
 * </ul>
 * </p>
 *
 * <p>使用示例：
 * <pre>
 * TransactionalMqSendSpec spec = new TransactionalMqSendSpec(
 *     "ORDER_TOPIC", "CREATE", "ORDER_123",
 *     message -&gt; { return State.COMMIT; },
 *     "订单创建失败"
 * );
 * </pre>
 * </p>
 *
 * @param topic                       目标 Topic
 * @param tag                         消息 Tag（可为 null）
 * @param businessKey                 业务键（用于消息去重和回查）
 * @param executor                    事务执行器（执行本地事务的回调）
 * @param failUreDetailWhenNotCommitted 事务未提交时的失败详情（可为 null，使用默认错误信息）
 */
public record TransactionalMqSendSpec(
        String topic,
        String tag,
        String businessKey,
        TransactionExecutor executor,
        String failUreDetailWhenNotCommitted
) {
}