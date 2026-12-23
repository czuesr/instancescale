package com.instancescale.rocketmq.dlg;


import com.instancescale.rocketmq.core.consumer.MessageContext;

/**
 * 死信消息处理器接口
 * <p>
 * 业务方实现此接口处理死信队列（DLQ）中的消息。
 * 死信消息是重试次数耗尽后仍未消费成功的消息。
 * </p>
 *
 * <p>使用场景：
 * <ul>
 *   <li>记录死信消息到数据库，供人工排查</li>
 *   <li>发送告警通知（飞书、钉钉等）</li>
 *   <li>执行补偿逻辑（如退款、回滚等）</li>
 * </ul>
 * </p>
 *
 * @param <T> 消息体类型
 */
public interface DeadLetterHandler<T> {

    /**
     * 处理死信消息
     *
     * @param message 消息体
     * @param context 消息上下文
     */
    void handleDeadLetter(T message, MessageContext context);

    /**
     * 是否需要发送告警
     * <p>默认返回 true，子类可覆盖此方法实现自定义告警策略。</p>
     *
     * @param message 消息体
     * @param context 消息上下文
     * @return true 表示需要发送告警
     */
    default boolean needAlert(T message, MessageContext context) {
        return true;
    }

    /**
     * 获取告警消息内容
     * <p>默认格式：死信消息: topic=xxx, messageId=xxx, msgId=xxx</p>
     *
     * @param message 消息体
     * @param context 消息上下文
     * @return 告警消息内容
     */
    default String getAlertMessage(T message, MessageContext context) {
        return String.format("死信消息: topic=%s, messageId=%s, msgId=%s",
                context.getTopic(), context.getMessageId(), context.getMsgId());
    }
}
