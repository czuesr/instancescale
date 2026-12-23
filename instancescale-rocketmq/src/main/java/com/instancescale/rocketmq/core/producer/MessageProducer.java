package com.instancescale.rocketmq.core.producer;

import com.instancescale.rocketmq.core.message.MQMessage;
import com.instancescale.rocketmq.core.message.MQSendResult;

import java.util.concurrent.CompletableFuture;

/**
 * 消息生产者接口
 * <p>
 * 定义所有消息发送模式的契约，由 {@link DefaultMessageProducer} 实现。
 * 支持同步、异步、单向、顺序、延迟等多种发送方式。
 * 业务方通过 MQTemplate 间接调用此接口，无需直接接触底层 Producer。
 * </p>
 *
 * <p>发送模式说明：
 * <ul>
 *   <li>send - 同步发送：阻塞等待 Broker 响应，适用于需要确认送达的场景（如订单创建）</li>
 *   <li>sendAsync - 异步发送：通过 CompletableFuture 获取结果，适用于高吞吐场景（如日志收集）</li>
 *   <li>sendOneway - 单向发送：不等待响应，适用于允许丢失的场景（如监控指标上报）</li>
 *   <li>sendOrderly - 顺序发送：保证同一 hashKey 的消息投递到同一队列（如数据库 Binlog 同步）</li>
 *   <li>sendDelay - 延迟发送：指定延迟时间后投递（如定时任务触发）</li>
 * </ul>
 * </p>
 *
 * <p>内部实现：
 * <ul>
 *   <li>所有发送方法最终委托给 RocketMQTemplate</li>
 *   <li>消息体通过 Jackson ObjectMapper 序列化为 JSON</li>
 *   <li>发送前自动填充线程上下文（UserContext/AdminContext）</li>
 *   <li>发送失败时统一包装为 InstanceScaleException 并携带错误码</li>
 * </ul>
 * </p>
 *
 * <p>错误处理：
 * <ul>
 *   <li>同步发送失败直接抛出 InstanceScaleException（SEND_FAILED）</li>
 *   <li>异步发送失败通过 CompletableFuture.completeExceptionally 传递异常</li>
 *   <li>单向发送失败直接抛出异常（无重试机制）</li>
 * </ul>
 * </p>
 */
public interface MessageProducer {

    /**
     * 同步发送消息（无 tag）
     * <p>阻塞等待 Broker 响应，适用于需要确认送达的场景。</p>
     *
     * @param topic   目标 Topic
     * @param message MQ 消息对象（已序列化为 JSON）
     * @param <T>     消息体类型
     * @return 发送结果（包含 success、msgId、messageId 等）
     */
    <T> MQSendResult send(String topic, MQMessage<T> message);

    /**
     * 同步发送消息（带 tag）
     * <p>tag 用于消息过滤，消费者可通过 tag 订阅感兴趣的消息。</p>
     *
     * @param topic   目标 Topic
     * @param tag     消息 Tag（可为 null）
     * @param message MQ 消息对象
     * @param <T>     消息体类型
     * @return 发送结果
     */
    <T> MQSendResult send(String topic, String tag, MQMessage<T> message);

    /**
     * 同步发送消息（便捷方法，自动包装为 MQMessage）
     * <p>简化调用，自动调用 MQMessage.of(body) 创建消息对象。</p>
     *
     * @param topic 目标 Topic
     * @param body  消息体
     * @param <T>   消息体类型
     * @return 发送结果
     */
    default <T> MQSendResult sendBody(String topic, T body) {
        return send(topic, MQMessage.of(body));
    }

    /**
     * 同步发送消息（带 tag，便捷方法）
     * <p>简化调用，自动调用 MQMessage.of(body) 创建消息对象。</p>
     *
     * @param topic 目标 Topic
     * @param tag   消息 Tag（可为 null）
     * @param body  消息体
     * @param <T>   消息体类型
     * @return 发送结果
     */
    default <T> MQSendResult sendBody(String topic, String tag, T body) {
        return send(topic, tag, MQMessage.of(body));
    }

    /**
     * 异步发送消息（返回 CompletableFuture）
     * <p>非阻塞发送，通过 CompletableFuture 异步获取结果。</p>
     *
     * @param topic   目标 Topic
     * @param message MQ 消息对象
     * @param <T>     消息体类型
     * @return CompletableFuture（可链式处理发送结果）
     */
    <T> CompletableFuture<MQSendResult> sendAsync(String topic, MQMessage<T> message);

    /**
     * 异步发送消息（带 tag）
     * <p>tag 用于消息过滤，消费者可通过 tag 订阅感兴趣的消息。</p>
     *
     * @param topic   目标 Topic
     * @param tag     消息 Tag（可为 null）
     * @param message MQ 消息对象
     * @param <T>     消息体类型
     * @return CompletableFuture
     */
    <T> CompletableFuture<MQSendResult> sendAsync(String topic, String tag, MQMessage<T> message);

    /**
     * 异步发送消息（便捷方法）
     * <p>简化调用，自动调用 MQMessage.of(body) 创建消息对象。</p>
     *
     * @param topic 目标 Topic
     * @param body  消息体
     * @param <T>   消息体类型
     * @return CompletableFuture
     */
    default <T> CompletableFuture<MQSendResult> sendAsyncBody(String topic, T body) {
        return sendAsync(topic, MQMessage.of(body));
    }

    /**
     * 单向发送消息（无响应，适用于日志/监控）
     * <p>不等待 Broker 响应，适用于允许丢失的场景（如监控指标上报）。</p>
     *
     * @param topic   目标 Topic
     * @param message MQ 消息对象
     * @param <T>     消息体类型
     */
    <T> void sendOneway(String topic, MQMessage<T> message);

    /**
     * 单向发送消息（带 tag）
     * <p>tag 用于消息过滤，消费者可通过 tag 订阅感兴趣的消息。</p>
     *
     * @param topic   目标 Topic
     * @param tag     消息 Tag（可为 null）
     * @param message MQ 消息对象
     * @param <T>     消息体类型
     */
    <T> void sendOneway(String topic, String tag, MQMessage<T> message);

    /**
     * 顺序发送消息（保证同一 hashKey 的消息投递到同一队列）
     * <p>适用于需要严格顺序消费的场景（如订单状态变更、数据库 Binlog 同步）。</p>
     *
     * @param topic   目标 Topic
     * @param message MQ 消息对象
     * @param hashKey 一致性 hash key（同一 hashKey 的消息会路由到同一队列）
     * @param <T>     消息体类型
     * @return 发送结果
     */
    <T> MQSendResult sendOrderly(String topic, MQMessage<T> message, String hashKey);

    /**
     * 顺序发送消息（带 tag）
     * <p>tag 用于消息过滤，消费者可通过 tag 订阅感兴趣的消息。</p>
     *
     * @param topic   目标 Topic
     * @param tag     消息 Tag（可为 null）
     * @param message MQ 消息对象
     * @param hashKey 一致性 hash key
     * @param <T>     消息体类型
     * @return 发送结果
     */
    <T> MQSendResult sendOrderly(String topic, String tag, MQMessage<T> message, String hashKey);

    /**
     * 延迟发送消息（指定延迟时间后投递）
     * <p>适用于定时任务触发、延迟通知等场景。</p>
     *
     * @param topic       目标 Topic
     * @param message     MQ 消息对象
     * @param delayMillis 延迟时间（毫秒），必须大于 0
     * @param <T>         消息体类型
     * @return 发送结果
     */
    <T> MQSendResult sendDelay(String topic, MQMessage<T> message, long delayMillis);

    /**
     * 延迟发送消息（带 tag）
     * <p>tag 用于消息过滤，消费者可通过 tag 订阅感兴趣的消息。</p>
     *
     * @param topic       目标 Topic
     * @param tag         消息 Tag（可为 null）
     * @param message     MQ 消息对象
     * @param delayMillis 延迟时间（毫秒），必须大于 0
     * @param <T>         消息体类型
     * @return 发送结果
     */
    <T> MQSendResult sendDelay(String topic, String tag, MQMessage<T> message, long delayMillis);
}
