package com.instancescale.rocketmq.core.producer;

/**
 * 异步发送回调接口
 * <p>
 * 封装异步消息发送的成功/失败回调，解耦调用方与 RocketMQ 原生回调。
 * 业务方实现此接口处理异步发送结果。
 * </p>
 *
 * <p>使用示例：
 * <pre>
 * mqTemplate.sendAsync(topic, message).thenAccept(result -> {
 *     if (result.isSuccess()) {
 *         log.info("消息发送成功: {}", result.getMessageId());
 *     }
 * }).exceptionally(ex -> {
 *     log.error("消息发送失败", ex);
 *     return null;
 * });
 * </pre>
 * </p>
 */
public interface SendCallback {

    /**
     * 发送成功回调
     *
     * @param messageId 业务消息 ID
     */
    void onSuccess(String messageId);

    /**
     * 发送失败回调
     *
     * @param throwable 发送异常
     */
    void onFailure(Throwable throwable);
}
