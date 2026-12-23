package com.instancescale.rocketmq.core.producer;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.instancescale.model.exception.InstanceScaleException;
import com.instancescale.rocketmq.config.RocketMQSendFailureClassifier;
import com.instancescale.rocketmq.config.RocketMQProperties;
import com.instancescale.rocketmq.core.message.MQMessage;
import com.instancescale.rocketmq.core.message.MQMessageThreadContextFiller;
import com.instancescale.rocketmq.core.message.MQSendResult;
import com.instancescale.rocketmq.errorcode.MqErrorCode;
import lombok.Builder;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendCallback;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.util.StringUtils;

import jakarta.annotation.Nullable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 默认消息生产者实现
 * <p>
 * 实现 {@link MessageProducer} 接口，提供完整的消息发送生命周期管理，
 * 包括消息序列化、线程上下文填充、发送重试、异常处理等。
 * </p>
 *
 * <p>核心职责：
 * <ul>
 *   <li>消息序列化：将 MQMessage 通过 Jackson ObjectMapper 序列化为 JSON 字符串</li>
 *   <li>线程上下文填充：发送前自动快照 UserContext 和 AdminContext</li>
 *   <li>发送重试：针对瞬态网络异常（如 ConnectException）自动重试</li>
 *   <li>异常处理：统一包装为 InstanceScaleException 并携带错误码</li>
 * </ul>
 * </p>
 *
 * <p>发送流程：
 * <pre>
 * send(topic, message)
 *   -> buildDestination(topic, tag)           // 构建 destination（topic:tag）
 *   -> buildSpringMessage(message)            // 序列化 MQMessage 为 Spring Message
 *     -> MQMessageThreadContextFiller.fillIfAbsent()  // 填充线程上下文
 *     -> objectMapper.writeValueAsString()    // JSON 序列化
 *   -> syncSendWithOptionalReconnect()        // 发送（支持可选重连）
 *   -> MQSendResult.from()                   // 构建发送结果
 * </pre>
 * </p>
 *
 * <p>重试策略：
 * <ul>
 *   <li>仅对瞬态网络异常（ConnectException、SocketTimeoutException 等）重试</li>
 *   <li>使用指数退避策略：初始 200ms，最大 5000ms，每次翻倍</li>
 *   <li>最大重试次数由 instancescale.rocketmq.send-reconnect.max-attempts 配置</li>
 *   <li>异步发送重试通过 ScheduledExecutorService 延迟执行，避免阻塞当前线程</li>
 * </ul>
 * </p>
 *
 * <p>错误码：
 * <ul>
 *   <li>SEND_FAILED - 消息发送失败（同步/异步/单向通用）</li>
 *   <li>SERIALIZE_FAILED - 消息序列化失败</li>
 * </ul>
 * </p>
 */
@Slf4j
public class DefaultMessageProducer implements MessageProducer {

    /** RocketMQ 模板，用于实际发送消息 */
    private final RocketMQTemplate rocketMQTemplate;
    /** Jackson 对象映射器，用于消息体 JSON 序列化/反序列化 */
    private final ObjectMapper objectMapper;
    /** RocketMQ 配置属性（超时时间、重试次数等） */
    private final RocketMQProperties properties;
    /** 异步发送重试调度器（可选，为 null 时使用 Thread.sleep 阻塞重试） */
    private final ScheduledExecutorService mqSendRetryScheduler;

    /**
     * 构造方法
     * <p>初始化生产者并记录配置信息到日志，便于运维排查。</p>
     *
     * @param rocketMQTemplate       RocketMQ 模板
     * @param objectMapper           Jackson 对象映射器
     * @param properties             RocketMQ 配置属性
     * @param mqSendRetryScheduler   异步发送重试调度器（可为 null）
     */
    @Builder
    public DefaultMessageProducer(RocketMQTemplate rocketMQTemplate, ObjectMapper objectMapper, RocketMQProperties properties, @Nullable ScheduledExecutorService mqSendRetryScheduler) {
        this.rocketMQTemplate = rocketMQTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.mqSendRetryScheduler = mqSendRetryScheduler;
        log.debug("[MQ-Producer] 同步发送配置: sendTimeout={}ms, retryTimes={}, sendReconnect={}, retryScheduler={}", properties.getProducer().getSendTimeout(), properties.getProducer().getRetryTimes(), properties.getSendReconnect().isEnabled(), mqSendRetryScheduler != null);
    }

    @Override
    public <T> MQSendResult send(String topic, MQMessage<T> message) {
        return send(topic, null, message);
    }

    /**
     * 同步发送消息（带 tag）
     * <p>完整的同步发送流程：构建 destination -> 序列化 -> 发送 -> 构建结果。</p>
     *
     * <p>发送流程：
     * <ol>
     *   <li>构建 destination（topic:tag 格式）</li>
     *   <li>调用 buildSpringMessage() 序列化消息体并填充线程上下文</li>
     *   <li>调用 syncSendWithOptionalReconnect() 发送（支持可选重连）</li>
     *   <li>将 RocketMQ 原生 SendResult 转换为 MQSendResult</li>
     * </ol>
     * </p>
     *
     * @param topic   目标 Topic
     * @param tag     消息 Tag（可为 null）
     * @param message MQ 消息对象
     * @param <T>     消息体类型
     * @return 发送结果
     * @throws InstanceScaleException 发送失败或序列化失败时抛出
     */
    @Override
    public <T> MQSendResult send(String topic, String tag, MQMessage<T> message) {
        String destination = buildDestination(topic, tag);
        long startTime = System.currentTimeMillis();
        log.debug("[MQ-Producer] 同步发送开始: destination={}, messageId={}, businessKey={}", destination, message.getMessageId(), message.getBusinessKey());
        try {
            Message<String> springMessage = buildSpringMessage(message);
            if (log.isTraceEnabled()) {
                log.trace("[MQ-Producer] 消息体: messageId={}, payload={}", message.getMessageId(), springMessage.getPayload());
            }
            SendResult sendResult = syncSendWithOptionalReconnect(destination, springMessage);
            long costMs = System.currentTimeMillis() - startTime;
            MQSendResult result = MQSendResult.from(sendResult, message.getMessageId());
            log.debug("[MQ-Producer] 同步发送成功: destination={}, messageId={}, msgId={}, sendStatus={}, queueId={}, queueOffset={}, costMs={}", destination, message.getMessageId(), sendResult.getMsgId(), sendResult.getSendStatus(), sendResult.getMessageQueue().getQueueId(), sendResult.getQueueOffset(), costMs);
            return result;
        } catch (Exception e) {
            long costMs = System.currentTimeMillis() - startTime;
            log.error("[MQ-Producer] 同步发送失败: destination={}, messageId={},businessKey={}, costMs={}, error={}", destination, message.getMessageId(), message.getBusinessKey(), costMs, e);
            throw new InstanceScaleException(MqErrorCode.SEND_FAILED, "同步消息发送失败：" + e.getMessage(), e);
        }
    }

    @Override
    public <T> CompletableFuture<MQSendResult> sendAsync(String topic, MQMessage<T> message) {
        return sendAsync(topic, null, message);
    }

    @Override
    public <T> CompletableFuture<MQSendResult> sendAsync(String topic, String tag, MQMessage<T> message) {
        String destination = buildDestination(topic, tag);
        CompletableFuture<MQSendResult> future = new CompletableFuture<>();
        long startTime = System.currentTimeMillis();
        log.debug("[MQ-Producer] 异步发送开始: destination={}, messageId={}, businessKey={}", destination, message.getMessageId(), message.getBusinessKey());
        try {
            Message<String> springMessage = buildSpringMessage(message);
            if (log.isTraceEnabled()) {
                log.trace("[MQ-Producer] 消息体: messageId={}, payload={}", message.getMessageId(), springMessage.getPayload());
            }
            submitAsyncSend(destination, springMessage, future, startTime, message, 1, properties.getSendReconnect().getInitialBackoffMs());
            log.debug("[MQ-Producer] 异步发送提交成功: destination={}, messageId={}, async={}", destination, message.getMessageId(), future.isDone());
        } catch (Exception e) {
            long costMs = System.currentTimeMillis() - startTime;
            log.error("[MQ-Producer] 异步发送提交失败: destination={}, messageId={}, costMs={}, error={}", destination, message.getMessageId(), costMs, e);
            future.completeExceptionally(new InstanceScaleException(MqErrorCode.SEND_FAILED, "异步消息提交失败：" + e.getMessage(), e));
        }
        return future;
    }

    @Override
    public <T> void sendOneway(String topic, MQMessage<T> message) {
        sendOneway(topic, null, message);
    }

    @Override
    public <T> void sendOneway(String topic, String tag, MQMessage<T> message) {
        String destination = buildDestination(topic, tag);
        long startTime = System.currentTimeMillis();
        log.debug("[MQ-Producer] 单向发送开始: destination={}, messageId={}, businessKey={}", destination, message.getMessageId(), message.getBusinessKey());
        try {
            Message<String> springMessage = buildSpringMessage(message);
            rocketMQTemplate.sendOneWay(destination, springMessage);
            long costMs = System.currentTimeMillis() - startTime;
            log.debug("[MQ-Producer] 单向发送完成: destination={}, messageId={}, costMs={}(无响应)", destination, message.getMessageId(), costMs);
        } catch (Exception e) {
            long costMs = System.currentTimeMillis() - startTime;
            log.error("[MQ-Producer] 单向发送失败: destination={}, messageId={}, costMs={}, error={}", destination, message.getMessageId(), costMs, e);
            throw new InstanceScaleException(MqErrorCode.SEND_FAILED, "单向消息发送失败：" + e.getMessage(), e);
        }
    }

    @Override
    public <T> MQSendResult sendOrderly(String topic, MQMessage<T> message, String hashKey) {
        return sendOrderly(topic, null, message, hashKey);
    }

    @Override
    public <T> MQSendResult sendOrderly(String topic, String tag, MQMessage<T> message, String hashKey) {
        String destination = buildDestination(topic, tag);
        long startTime = System.currentTimeMillis();
        log.debug("[MQ-Producer] 顺序发送开始: destination={}, messageId={}, hashKey={}, businessKey={}", destination, message.getMessageId(), hashKey, message.getBusinessKey());
        try {
            Message<String> springMessage = buildSpringMessage(message);
            SendResult sendResult = syncSendOrderlyWithOptionalReconnect(destination, springMessage, hashKey);
            long costMs = System.currentTimeMillis() - startTime;
            MQSendResult result = MQSendResult.from(sendResult, message.getMessageId());
            log.debug("[MQ-Producer] 顺序发送成功: destination={}, messageId={}, msgId={}, queueId={}, " + "queueOffset={}, costMs={}", destination, message.getMessageId(), sendResult.getMsgId(), sendResult.getMessageQueue().getQueueId(), sendResult.getQueueOffset(), costMs);
            return result;
        } catch (Exception e) {
            long costMs = System.currentTimeMillis() - startTime;
            log.error("[MQ-Producer] 顺序发送失败: destination={}, messageId={}, costMs={}, error={}", destination, message.getMessageId(), costMs, e);
            throw new InstanceScaleException(MqErrorCode.SEND_FAILED, "顺序消息发送失败：" + e.getMessage(), e);
        }
    }

    @Override
    public <T> MQSendResult sendDelay(String topic, MQMessage<T> message, long delayMillis) {
        return sendDelay(topic, null, message, delayMillis);
    }

    @Override
    public <T> MQSendResult sendDelay(String topic, String tag, MQMessage<T> message, long delayMillis) {
        if (delayMillis <= 0) {
            throw new InstanceScaleException(MqErrorCode.SEND_FAILED, "延迟发送时间必须大于 0，当前：" + delayMillis);
        }
        String destination = buildDestination(topic, tag);
        long startTime = System.currentTimeMillis();
        log.debug("[MQ-Producer] 延迟发送开始: destination={}, messageId={}, delayMillis={}, businessKey={}", destination, message.getMessageId(), delayMillis, message.getBusinessKey());
        try {
            Message<String> springMessage = buildSpringMessage(message);
            SendResult sendResult = syncSendDelayWithOptionalReconnect(destination, springMessage, delayMillis);
            long costMs = System.currentTimeMillis() - startTime;
            MQSendResult result = MQSendResult.from(sendResult, message.getMessageId());
            log.debug("[MQ-Producer] 延迟发送成功: destination={}, messageId={}, msgId={}, queueId={}, " + "queueOffset={}, costMs={}", destination, message.getMessageId(), sendResult.getMsgId(), sendResult.getMessageQueue().getQueueId(), sendResult.getQueueOffset(), costMs);
            return result;
        } catch (Exception e) {
            long costMs = System.currentTimeMillis() - startTime;
            log.error("[MQ-Producer] 延迟发送失败: destination={}, messageId={}, costMs={}, error={}", destination, message.getMessageId(), costMs, e);
            throw new InstanceScaleException(MqErrorCode.SEND_FAILED, "延迟消息发送失败：" + e.getMessage(), e);
        }
    }

    /**
     * 同步发送消息（带可选重连）
     * <p>
     * 根据配置决定是否启用发送重连。
     * 启用时，对瞬态网络异常进行指数退避重试。
     * </p>
     *
     * <p>重试逻辑：
     * <ol>
     *   <li>如果未启用重连或最大重试次数 <= 1，直接发送</li>
     *   <li>否则，捕获异常后判断是否为瞬态网络异常</li>
     *   <li>是瞬态异常：等待退避时间后重试（指数退避：200ms -> 400ms -> 800ms ...）</li>
     *   <li>非瞬态异常：直接抛出，不重试</li>
     *   <li>重试次数耗尽：抛出最后一次异常</li>
     * </ol>
     * </p>
     *
     * @param destination  目标地址（topic:tag 格式）
     * @param springMessage Spring Message 对象
     * @return RocketMQ 原生发送结果
     * @throws Exception 发送失败或重试耗尽时抛出
     */
    private SendResult syncSendWithOptionalReconnect(String destination, Message<String> springMessage) throws Exception {
        RocketMQProperties.SendReconnectConfig cfg = properties.getSendReconnect();
        int timeout = properties.getProducer().getSendTimeout();
        if (!cfg.isEnabled() || cfg.getMaxAttempts() <= 1) {
            return rocketMQTemplate.syncSend(destination, springMessage, timeout);
        }
        long backoff = Math.max(0L, cfg.getInitialBackoffMs());
        Exception last = null;
        for (int attempt = 1; attempt <= cfg.getMaxAttempts(); attempt++) {
            try {
                return rocketMQTemplate.syncSend(destination, springMessage, timeout);
            } catch (Exception e) {
                last = e;
                if (attempt >= cfg.getMaxAttempts() || !RocketMQSendFailureClassifier.isTransientNetwork(e)) {
                    throw e;
                }
                log.warn("[MQ-Producer] 同步发送遇到可恢复网络异常，{}/{} 次尝试后等待 {}ms 再重试: {}", attempt, cfg.getMaxAttempts(), backoff, e.toString());
                sleepQuietly(backoff);
                backoff = Math.min(backoff <= 0 ? cfg.getInitialBackoffMs() : backoff * 2, cfg.getMaxBackoffMs());
            }
        }
        throw last != null ? last : new IllegalStateException("同步发送重试结束但未返回结果");
    }

    private SendResult syncSendOrderlyWithOptionalReconnect(String destination, Message<String> springMessage, String hashKey) throws Exception {
        RocketMQProperties.SendReconnectConfig cfg = properties.getSendReconnect();
        int timeout = properties.getProducer().getSendTimeout();
        if (!cfg.isEnabled() || cfg.getMaxAttempts() <= 1) {
            return rocketMQTemplate.syncSendOrderly(destination, springMessage, hashKey, timeout);
        }
        long backoff = Math.max(0L, cfg.getInitialBackoffMs());
        Exception last = null;
        for (int attempt = 1; attempt <= cfg.getMaxAttempts(); attempt++) {
            try {
                return rocketMQTemplate.syncSendOrderly(destination, springMessage, hashKey, timeout);
            } catch (Exception e) {
                last = e;
                if (attempt >= cfg.getMaxAttempts() || !RocketMQSendFailureClassifier.isTransientNetwork(e)) {
                    throw e;
                }
                log.warn("[MQ-Producer] 顺序发送遇到可恢复网络异常，{}/{} 次尝试后等待 {}ms 再重试: {}", attempt, cfg.getMaxAttempts(), backoff, e.toString());
                sleepQuietly(backoff);
                backoff = Math.min(backoff <= 0 ? cfg.getInitialBackoffMs() : backoff * 2, cfg.getMaxBackoffMs());
            }
        }
        throw last != null ? last : new IllegalStateException("顺序发送重试结束但未返回结果");
    }

    private SendResult syncSendDelayWithOptionalReconnect(String destination, Message<String> springMessage, long delayMillis) throws Exception {
        RocketMQProperties.SendReconnectConfig cfg = properties.getSendReconnect();
        int timeout = properties.getProducer().getSendTimeout();
        if (!cfg.isEnabled() || cfg.getMaxAttempts() <= 1) {
            return rocketMQTemplate.syncSendDelayTimeMills(destination, springMessage, delayMillis);
        }
        long backoff = Math.max(0L, cfg.getInitialBackoffMs());
        Exception last = null;
        for (int attempt = 1; attempt <= cfg.getMaxAttempts(); attempt++) {
            try {
                return rocketMQTemplate.syncSendDelayTimeMills(destination, springMessage, delayMillis);
            } catch (Exception e) {
                last = e;
                if (attempt >= cfg.getMaxAttempts() || !RocketMQSendFailureClassifier.isTransientNetwork(e)) {
                    throw e;
                }
                log.warn("[MQ-Producer] 延迟发送遇到可恢复网络异常，{}/{} 次尝试后等待 {}ms 再重试: {}", attempt, cfg.getMaxAttempts(), backoff, e.toString());
                sleepQuietly(backoff);
                backoff = Math.min(backoff <= 0 ? cfg.getInitialBackoffMs() : backoff * 2, cfg.getMaxBackoffMs());
            }
        }
        throw last != null ? last : new IllegalStateException("延迟发送重试结束但未返回结果");
    }

    /**
     * 异步发送重试逻辑
     * <p>
     * 提交异步发送任务，失败时根据配置决定是否重试。
     * 重试通过 ScheduledExecutorService 延迟执行，避免阻塞当前线程。
     * </p>
     *
     * <p>重试流程：
     * <ol>
     *   <li>提交异步发送任务到 RocketMQTemplate</li>
     *   <li>成功回调：构建 MQSendResult 并 complete future</li>
     *   <li>失败回调：判断是否为瞬态网络异常且未超过最大重试次数</li>
     *   <li>是瞬态异常：延迟等待后重试（指数退避）</li>
     *   <li>非瞬态异常或重试耗尽：completeExceptionally 传递异常</li>
     * </ol>
     * </p>
     *
     * @param destination    目标地址
     * @param springMessage  Spring Message 对象
     * @param future         CompletableFuture（用于异步获取结果）
     * @param startTime      发送开始时间（用于计算耗时）
     * @param message        原始 MQMessage（用于获取 messageId）
     * @param attempt        当前重试次数（从 1 开始）
     * @param nextBackoffMs  下次重试的退避时间（毫秒）
     */
    private void submitAsyncSend(String destination, Message<String> springMessage, CompletableFuture<MQSendResult> future, long startTime, MQMessage<?> message, int attempt, long nextBackoffMs) {
        RocketMQProperties.SendReconnectConfig cfg = properties.getSendReconnect();
        int timeout = properties.getProducer().getSendTimeout();
        rocketMQTemplate.asyncSend(destination, springMessage, new SendCallback() {
            @Override
            public void onSuccess(SendResult sendResult) {
                long costMs = System.currentTimeMillis() - startTime;
                MQSendResult result = MQSendResult.from(sendResult, message.getMessageId());
                log.debug("[MQ-Producer] 异步发送成功: destination={}, messageId={}, msgId={}, queueId={}, costMs={}", destination, message.getMessageId(), sendResult.getMsgId(), sendResult.getMessageQueue().getQueueId(), costMs);
                future.complete(result);
            }

            @Override
            public void onException(Throwable e) {
                if (!cfg.isEnabled() || attempt >= cfg.getMaxAttempts() || !RocketMQSendFailureClassifier.isTransientNetwork(e)) {
                    long costMs = System.currentTimeMillis() - startTime;
                    log.error("[MQ-Producer] 异步发送失败: destination={}, messageId={}, costMs={}",
                            destination, message.getMessageId(), costMs, e);
                    future.completeExceptionally(new InstanceScaleException(MqErrorCode.SEND_FAILED, "异步消息发送失败: " + e.getMessage(), e));
                    return;
                }
                long wait = Math.max(0L, nextBackoffMs);
                log.warn("[MQ-Producer] 异步发送遇可恢复网络异常, {}/{} 次尝试后等待 {}ms 再重试: {}", attempt, cfg.getMaxAttempts(), wait, e.toString());
                long followBackoff = Math.min(wait <= 0 ? cfg.getInitialBackoffMs() : wait * 2, cfg.getMaxBackoffMs());
                Runnable retry = () -> submitAsyncSend(destination, springMessage, future, startTime, message, attempt + 1, followBackoff);
                if (mqSendRetryScheduler != null) {
                    mqSendRetryScheduler.schedule(retry, wait, TimeUnit.MILLISECONDS);
                } else {
                    sleepQuietly(wait);
                    retry.run();
                }
            }
        }, timeout);
    }

    /**
     * 静默休眠方法
     * <p>休眠指定时间，中断时恢复中断标志（避免吞掉中断异常）。</p>
     *
     * @param millis 休眠时间（毫秒），小于等于 0 时不休眠
     */
    private static void sleepQuietly(Long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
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
     * <p>RocketMQ 消息头说明：
     * <ul>
     *   <li>KEYS - 用于消息查询和幂等检查（RocketMQ 控制台可通过 KEYS 搜索消息）</li>
     *   <li>messageId - 业务消息 ID（用于业务层关联和链路追踪）</li>
     * </ul>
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
            log.trace("[MQ-Producer] 序列化消息: messageId={}, payloadLength={}", message.getMessageId(), payload.length());
            return MessageBuilder.withPayload(payload).setHeader("KEYS", message.getBusinessKey()).setHeader("messageId", message.getMessageId()).build();
        } catch (JacksonException e) {
            log.error("[MQ-Producer] 消息序列化失败: messageId={}", message.getMessageId(), e);
            throw new InstanceScaleException(MqErrorCode.SERIALIZE_FAILED, "消息序列化失败", e);
        }
    }
}