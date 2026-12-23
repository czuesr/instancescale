package com.instancescale.rocketmq.core.consumer;

/**
 * 消息处理器接口
 * <p>
 * 业务方实现此接口处理具体的消息消费逻辑。
 * 返回 {@link ConsumeResult} 告知框架消费结果，决定是否重试。
 * </p>
 *
 * <p>使用示例：
 * <pre>
 * public class OrderMessageHandler implements MessageHandler&lt;OrderDTO&gt; {
 *     {@literal @}Override
 *     public ConsumeResult handle(OrderDTO order, MessageContext context) {
 *         try {
 *             orderService.processOrder(order);
 *             return ConsumeResult.SUCCESS;
 *         } catch (BusinessException e) {
 *             return ConsumeResult.FAIL;  // 业务异常，不重试
 *         } catch (Exception e) {
 *             return ConsumeResult.RETRY;  // 系统异常，重试
 *         }
 *     }
 * }
 * </pre>
 * </p>
 *
 * <p>结果说明：
 * <ul>
 *   <li>SUCCESS - 消费成功，消息确认（从队列中移除）</li>
 *   <li>RETRY - 需要重试，框架将触发重投（进入重试队列）</li>
 *   <li>FAIL - 消费失败（不可恢复），不再重试（可能进 DLQ）</li>
 * </ul>
 * </p>
 *
 * @param <T> 消息体类型
 */
public interface MessageHandler<T> {

    /**
     * 处理消息
     *
     * @param message 消息体（已反序列化为业务对象）
     * @param context 消息上下文（包含 topic、tag、reconsumeTimes 等元数据）
     * @return 消费结果（SUCCESS/RETRY/FAIL）
     */
    ConsumeResult handle(T message, MessageContext context);

    /**
     * 消费结果枚举
     * <p>
     * 定义消息消费的三种结果，决定消息的最终处理方式。
     * </p>
     */
    enum ConsumeResult {
        /** 消费成功，消息确认（从队列中移除，消费者收到 ACK） */
        SUCCESS,
        /** 需要重试，框架将触发重投（进入重试队列，稍后重新消费） */
        RETRY,
        /** 消费失败（不可恢复），不再重试（可能进入死信队列 DLQ） */
        FAIL
    }

}
