package com.instancescale.rocketmq.core.consumer;

import com.instancescale.model.exception.InstanceScaleException;
import com.instancescale.rocketmq.config.RocketMQProperties;
import com.instancescale.rocketmq.core.message.MQMessage;
import com.instancescale.rocketmq.errorcode.MqErrorCode;
import com.instancescale.rocketmq.idempotent.IdempotentStrategy;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.common.message.MessageExt;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.apache.rocketmq.spring.core.RocketMQTemplate;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.env.Environment;
import org.springframework.messaging.support.MessageBuilder;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * 通用消息消费者抽象基类
 * <p>
 * 实现 RocketMQListener 接口，提供完整的消息消费生命周期管理，
 * 包括消息反序列化、幂等检查、业务处理、重试控制和 DLQ 投递。
 * </p>
 *
 * <p>消费流程：
 * <pre>
 * onMessage(MessageExt)
 *   -> 反序列化消息体（泛型安全）
 *   -> 构建 MessageContext
 *   -> 幂等检查（可选）
 *   -> 执行业务处理 handleMessage()
 *   -> 结果处理：SUCCESS/RETRY/FAIL
 *   -> 异常处理：重试次数耗尽 -> onConsumeExhausted() + DLQ
 * </pre>
 * </p>
 *
 * <p>泛型使用：
 * 业务方继承此类并指定消息体类型，如：
 * <pre>
 * public class OrderConsumer extends AbstractMessageConsumer&lt;OrderDTO&gt; {
 *     protected ConsumeResult handleMessage(OrderDTO body, MessageContext ctx) {
 *         // 处理订单消息
 *         return ConsumeResult.SUCCESS;
 *     }
 * }
 * </pre>
 * </p>
 *
 * <p>重试策略：
 * <ul>
 *   <li>优先使用 @RocketMQMessageListener 注解的 maxReconsumeTimes</li>
 *   <li>注解未配置时使用 instancescale.rocketmq.consumer.max-reconsume-times</li>
 *   <li>重试耗尽后回调 onConsumeExhausted()，可选主动投递到 DLQ</li>
 * </ul>
 * </p>
 *
 * @param <T> 消息体类型
 */
@Slf4j
public abstract class AbstractMessageConsumer<T> implements RocketMQListener<MessageExt> {
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    @Autowired
    protected ObjectMapper objectMapper;
    @Autowired(required = false)
    protected IdempotentStrategy idempotentStrategy;
    @Autowired
    protected RocketMQProperties properties;
    @Autowired(required = false)
    private RocketMQTemplate rocketMQTemplate;
    @Autowired
    private Environment environment;
    /** 缓存的消费者组名（避免重复解析注解） */
    private volatile String cachedConsumerGroup;
    /** 缓存的注解级最大重试次数（避免重复解析注解） */
    private volatile int cachedAnnotationMaxReconsumeTimes = Integer.MIN_VALUE;

    /**
     * 是否启用幂等检查
     * <p>当幂等开关开启且 IdempotentStrategy 已注入时启用。</p>
     */
    protected boolean enableIdempotent() {
        return properties.getIdempotent().isEnabled() && idempotentStrategy != null;
    }

    /**
     * 获取幂等 key（子类可覆盖自定义幂等策略）
     * <p>默认使用消息的 messageId 作为幂等 key。</p>
     *
     * @param message MQ 消息
     * @param context 消息上下文
     * @return 幂等 key
     */
    protected String getIdempotentKey(MQMessage<T> message, MessageContext context) {
        return message.getMessageId();
    }

    /**
     * 获取最大重试次数
     * <p>优先使用注解配置，其次使用全局配置。</p>
     */
    protected int getMaxReconsumeTimes() {
        int annotationValue = resolveAnnotationMaxReconsumeTimes();
        if (annotationValue != -1) {
            return annotationValue;
        }
        return properties.getConsumer().getMaxReconsumeTimes();
    }

    /**
     * 消息接收入口（RocketMQ 回调）
     * <p>完整的消费生命周期管理，包括日志记录、反序列化、幂等检查、业务处理和异常处理。</p>
     *
     * @param messageExt RocketMQ 原始消息
     */
    @Override
    public void onMessage(MessageExt messageExt) {
        long startTime = System.currentTimeMillis();
        String msgId = messageExt.getMsgId();
        String topic = messageExt.getTopic();
        String tags = messageExt.getTags();
        int reconsumeTimes = messageExt.getReconsumeTimes();
        int queueId = messageExt.getQueueId();
        long queueOffset = messageExt.getQueueOffset();
        String bornTime = formatTimestamp(messageExt.getBornTimestamp());
        String storeTime = formatTimestamp(messageExt.getStoreTimestamp());
        long messageAge = System.currentTimeMillis() - messageExt.getBornTimestamp();
        // 记录消息接收日志
        log.debug("[MQ-Consumer] ========== 收到消息 ==========");
        log.debug("[MQ-Consumer] topic={}, tags={}, msgId={}", topic, tags, msgId);
        log.debug("[MQ-Consumer] queueId={}, queueOffset={}, reconsumeTimes={}", queueId, queueOffset, reconsumeTimes);
        log.debug("[MQ-Consumer] bornTime={}, storeTime={}, messageAge={}ms", bornTime, storeTime, messageAge);
        log.debug("[MQ-Consumer] 消息属性: keys={}, delayTimeLevel={}",
                messageExt.getKeys(), messageExt.getDelayTimeLevel());
        log.debug("[MQ-Consumer] 消费者配置: idempotent={}, strategyPresent={}, maxReconsumeTimes={}",
                enableIdempotent(), idempotentStrategy != null, getMaxReconsumeTimes());
        try {
            // 1. 反序列化消息体
            String body = new String(messageExt.getBody(), StandardCharsets.UTF_8);
            log.debug("[MQ-Consumer] 消息体长度: {} bytes", body.length());
            if (log.isTraceEnabled()) {
                log.trace("[MQ-Consumer] 消息体内容: {}", body);
            }
            long deserializeStart = System.currentTimeMillis();
            MQMessage<T> mqMessage = deserialize(body);
            long deserializeCost = System.currentTimeMillis() - deserializeStart;
            log.debug("[MQ-Consumer] 反序列化完成: messageId={}, businessKey={}, costMs={}",
                    mqMessage.getMessageId(), mqMessage.getBusinessKey(), deserializeCost);
            // 2. 构建消息上下文
            MessageContext context = buildContext(messageExt, mqMessage);
            log.debug("[MQ-Consumer] 消息上下文构建完成: traceId={}", context.getTraceId());
            // 3. 幂等检查（可选）
            if (enableIdempotent() && idempotentStrategy != null) {
                String idempotentKey = getIdempotentKey(mqMessage, context);
                log.debug("[MQ-Consumer] 幂等检查: idempotentKey={}", idempotentKey);
                if (!tryConsumeWithIdempotent(idempotentKey, mqMessage, context)) {
                    long totalCost = System.currentTimeMillis() - startTime;
                    log.debug("[MQ-Consumer] 消息跳过(已消费): messageId={}, totalCostMs={}",
                            mqMessage.getMessageId(), totalCost);
                    return;
                }
            } else {
                if (enableIdempotent() && idempotentStrategy == null) {
                    log.warn("[MQ-Consumer] 幂等逻辑要求开启但未注入 IdempotentStrategy（请配置 Redis 与 StringRedisTemplate，或关闭 instancescale.rocketmq.idempotent.enabled），" +
                                    "本次按非幂等处理 messageId={}",
                            mqMessage.getMessageId());
                } else {
                    log.debug("[MQ-Consumer] 幂等检查已禁用，直接处理消息");
                }
                // 4. 直接执行业务处理（无幂等）
                doHandleMessage(mqMessage, context);
            }
            long totalCost = System.currentTimeMillis() - startTime;
            log.debug("[MQ-Consumer] 消息处理完成: messageId={}, totalCostMs={}", mqMessage.getMessageId(), totalCost);
        } catch (InstanceScaleException e) {
            long totalCost = System.currentTimeMillis() - startTime;
            log.error("[MQ-Consumer] 消息处理失败(InstanceScaleException): msgId=" + msgId + ", errorCode=" + e.getErrorCode()
                    + ", costMs=" + totalCost + ", error=" + e, e);
            // 检查重试次数是否耗尽
            if (handleRetryExhausted(messageExt, reconsumeTimes, msgId, e)) {
                return;
            }
            throw e;
        } catch (Exception e) {
            long totalCost = System.currentTimeMillis() - startTime;
            log.error("[MQ-Consumer] 消息处理异常: msgId=" + msgId + ", costMs=" + totalCost + ", error=" + e, e);
            if (handleRetryExhausted(messageExt, reconsumeTimes, msgId, e)) {
                return;
            }
            throw new InstanceScaleException(MqErrorCode.CONSUME_FAILED, "消息消费失败", e);
        }
    }

    /**
     * 处理重试次数耗尽的情况
     * <p>
     * 当重试次数达到上限时，回调 onConsumeExhausted() 让业务方做兜底处理，
     * 并返回 true 表示不再抛出异常（消息不进 DLQ）。
     * </p>
     *
     * <p>处理逻辑：
     * <ol>
     *   <li>获取最大重试次数（优先使用注解配置，其次使用全局配置）</li>
     *   <li>比较当前重试次数与最大重试次数</li>
     *   <li>重试耗尽：回调 onConsumeExhausted()，可选主动发送到 DLQ</li>
     *   <li>未耗尽：返回 false，继续重试</li>
     * </ol>
     * </p>
     *
     * <p>DLQ 投递策略：
     * 当配置 instancescale.rocketmq.consumer.dlq-one-exhausted=true 时，
     * 重试耗尽后主动将消息发送到 %DLQ%{consumerGroup}。
     * 否则由 RocketMQ 自动处理（默认行为）。
     * </p>
     *
     * @param messageExt    RocketMQ 原始消息
     * @param reconsumeTimes 当前重试次数
     * @param msgId         消息 ID
     * @param e             消费异常
     * @return true 表示重试耗尽已处理，false 表示继续重试
     */
    private boolean handleRetryExhausted(MessageExt messageExt, int reconsumeTimes, String msgId, Exception e) {
        int maxRetry = getMaxReconsumeTimes();
        if (maxRetry > 0 && reconsumeTimes >= maxRetry) {
            log.error("[MQ-Consumer] ========== 消息重试次数耗尽 ==========");
            log.error("[MQ-Consumer] msgId={}, reconsumeTimes={}, maxRetry={}", msgId, reconsumeTimes, maxRetry);
            log.error("[MQ-Consumer] 框架层停止重试，返回 CONSUME_SUCCESS（消息不进 DLQ），请在 onConsumeExhausted 回调中做兜底处理");
            onConsumeExhausted(messageExt, e);
            // 可选：主动发送到 DLQ
            if (properties.getConsumer().isDlqOneExhausted()) {
                sendToDlq(messageExt);
            }
            return true;
        }
        log.warn("[MQ-Consumer] 消息将重试: msgId={}, currentRetry={}, maxRetry={}", msgId, reconsumeTimes, maxRetry);
        return false;
    }

    /**
     * 主动将消息发送到死信队列（DLQ）
     * <p>
     * 当配置 dlq-one-exhausted=true 时，重试耗尽后主动投递到 %DLQ%{consumerGroup}。
     * 默认由 RocketMQ 自动处理，此方法提供更灵活的 DLQ 投递控制。
     * </p>
     *
     * <p>DLQ Topic 格式：%DLQ%{consumerGroup}（RocketMQ 约定格式）</p>
     *
     * @param messageExt RocketMQ 原始消息
     */
    private void sendToDlq(MessageExt messageExt) {
        if (rocketMQTemplate == null) {
            log.warn("[MQ-Consumer] RocketMQTemplate 未注入，无法主动发送至 DLQ，msgId={}", messageExt.getMsgId());
            return;
        }
        String consumerGroup = resolveConsumerGroup();
        if (consumerGroup == null || consumerGroup.isBlank()) {
            log.warn("[MQ-Consumer] 无法解析 consumerGroup，跳过主动 DLQ 发送，msgId={}", messageExt.getMsgId());
            return;
        }
        String dlqTopic = "%DLQ%" + consumerGroup;
        try {
            rocketMQTemplate.syncSend(dlqTopic, MessageBuilder.withPayload(messageExt.getBody()).build());
            log.info("[MQ-Consumer] 消息已主动发送至 DLQ: dlqTopic={}, msgId={}", dlqTopic, messageExt.getMsgId());
        } catch (Exception ex) {
            log.error("[MQ-Consumer] 主动发送 DLQ 失败: dlqTopic=" + dlqTopic + ", msgId=" + messageExt.getMsgId() + ", error=" + ex, ex);
        }
    }

    /**
     * 解析 @RocketMQMessageListener 注解配置（缓存结果）
     * <p>
     * 通过反射获取 @RocketMQMessageListener 注解的 consumerGroup 和 maxReconsumeTimes。
     * 使用双重检查锁（DCL）缓存结果，避免重复解析注解。
     * </p>
     *
     * <p>解析的配置：
     * <ul>
     *   <li>consumerGroup - 消费者组名（支持占位符解析，如 ${rocketmq.consumer.group}）</li>
     *   <li>maxReconsumeTimes - 注解级最大重试次数（-1 表示未配置，使用全局配置）</li>
     * </ul>
     * </p>
     */
    private void resolveAnnotationOnce() {
        if (cachedConsumerGroup != null && cachedAnnotationMaxReconsumeTimes != Integer.MIN_VALUE) {
            return;
        }
        synchronized (this) {
            if (cachedConsumerGroup != null && cachedAnnotationMaxReconsumeTimes != Integer.MIN_VALUE) {
                return;
            }
            RocketMQMessageListener annotation =
                    AnnotationUtils.findAnnotation(this.getClass(), RocketMQMessageListener.class);
            if (annotation != null) {
                cachedConsumerGroup = environment.resolvePlaceholders(annotation.consumerGroup());
                cachedAnnotationMaxReconsumeTimes = annotation.maxReconsumeTimes();
                log.debug("[MQ-Consumer] 解析注解: consumerGroup={}, maxReconsumeTimes={}",
                        cachedConsumerGroup, cachedAnnotationMaxReconsumeTimes);
            } else {
                cachedConsumerGroup = "";
                cachedAnnotationMaxReconsumeTimes = -1;
            }
        }
    }

    private String resolveConsumerGroup() {
        resolveAnnotationOnce();
        return cachedConsumerGroup;
    }

    private int resolveAnnotationMaxReconsumeTimes() {
        resolveAnnotationOnce();
        return cachedAnnotationMaxReconsumeTimes;
    }

    /**
     * 带幂等检查的消息消费
     * <p>
     * 幂等流程：获取锁 -> 执行业务 -> 标记已消费 / 释放锁。
     * 基于 Redis 的分布式锁实现，保证同一消息在分布式环境下不被重复消费。
     * </p>
     *
     * <p>幂等状态机：
     * <pre>
     * NOT_CONSUMED --[tryMarkConsuming]--> CONSUMING --[markConsumed]--> CONSUMED
     *                                    CONSUMING --[markFailed]-----> NOT_CONSUMED（可重试）
     * </pre>
     * </p>
     *
     * <p>处理逻辑：
     * <ol>
     *   <li>尝试获取消费锁（tryMarkConsuming）</li>
     *   <li>获取成功：执行业务处理 -> 标记已消费（markConsumed）</li>
     *   <li>获取失败：判断消息是否已消费 -> 已消费则跳过；消费中则抛出异常触发重试</li>
     *   <li>业务处理失败：释放锁（markFailed），允许消息重试消费</li>
     * </ol>
     * </p>
     *
     * @param idempotentKey 幂等键
     * @param message       MQ 消息对象
     * @param context       消息上下文
     * @return true 表示消费成功，false 表示消息已消费（跳过）
     * @throws InstanceScaleException 消费中或消费失败时抛出
     */
    private boolean tryConsumeWithIdempotent(String idempotentKey, MQMessage<T> message, MessageContext context) {
        long consumingExpire = properties.getIdempotent().getConsumingExpireSeconds();
        long expireSeconds = properties.getIdempotent().getExpireSeconds();
        log.debug("[MQ-Consumer] 幂等配置: consumingExpire={}s, expireSeconds={}s", consumingExpire, expireSeconds);
        log.debug("[MQ-Consumer] 尝试获取消费锁: idempotentKey={}", idempotentKey);
        if (!idempotentStrategy.tryMarkConsuming(idempotentKey, consumingExpire)) {
            if (idempotentStrategy.isConsumed(idempotentKey)) {
                log.debug("[MQ-Consumer] 幂等检查: 消息已消费，跳过处理: messageId={}, idempotentKey={}",
                        message.getMessageId(), idempotentKey);
                return false;
            }
            log.debug("[MQ-Consumer] 幂等检查: 消息正在被其他消费者处理，稍后重试: messageId={}, idempotentKey={}",
                    message.getMessageId(), idempotentKey);
            throw new InstanceScaleException(MqErrorCode.IDEMPOTENT_CHECK_FAILED, "消息正在消费中");
        }
        log.debug("[MQ-Consumer] 消费锁获取成功: idempotentKey={}", idempotentKey);
        try {
            doHandleMessage(message, context);
            idempotentStrategy.markConsumed(idempotentKey, expireSeconds);
            log.debug("[MQ-Consumer] 幂等标记: 消费成功，标记为已消费: idempotentKey={}, expireSeconds={}",
                    idempotentKey, expireSeconds);
            return true;
        } catch (Exception e) {
            idempotentStrategy.markFailed(idempotentKey);
            log.debug("[MQ-Consumer] 幂等标记: 消费失败，释放锁: idempotentKey={}", idempotentKey);
            throw e;
        }
    }

    /**
     * 执行业务消息处理
     * <p>
     * 调用子类实现的 handleMessage() 方法，并根据返回结果决定后续行为。
     * 消费结果决定消息的最终处理方式。
     * </p>
     *
     * <p>结果处理：
     * <ul>
     *   <li>SUCCESS - 消费成功，消息确认</li>
     *   <li>RETRY - 需要重试，抛出 InstanceScaleException 触发 RocketMQ 重投</li>
     *   <li>FAIL - 消费失败（不可恢复），不再重试</li>
     * </ul>
     * </p>
     *
     * @param message MQ 消息对象
     * @param context 消息上下文
     */
    private void doHandleMessage(MQMessage<T> message, MessageContext context) {
        log.debug("[MQ-Consumer] 开始执行业务处理: messageId={}", message.getMessageId());

        long handleStart = System.currentTimeMillis();
        MessageHandler.ConsumeResult result = handleMessage(message.getBody(), context);
        long handleCost = System.currentTimeMillis() - handleStart;

        switch (result) {
            case SUCCESS:
                log.debug("[MQ-Consumer] 业务处理成功: messageId={}, result=SUCCESS, costMs={}",
                        message.getMessageId(), handleCost);
                break;
            case RETRY:
                log.warn("[MQ-Consumer] 业务处理需要重试: messageId={}, result=RETRY, costMs={}",
                        message.getMessageId(), handleCost);
                throw new InstanceScaleException(MqErrorCode.CONSUME_FAILED, "消息消费需要重试");
            case FAIL:
                log.error("[MQ-Consumer] 业务处理失败(不重试): messageId={}, result=FAIL, costMs={}",
                        message.getMessageId(), handleCost);
                break;
        }
    }

    /**
     * 业务消息处理方法（子类实现）
     * <p>
     * 业务方实现此方法处理具体的消息消费逻辑。
     * 返回 {@link MessageHandler.ConsumeResult} 告知框架消费结果，决定是否重试。
     * </p>
     *
     * @param body    消息体（已反序列化为业务对象）
     * @param context 消息上下文（包含 topic、tag、reconsumeTimes 等元数据）
     * @return 消费结果（SUCCESS/RETRY/FAIL）
     */
    protected abstract MessageHandler.ConsumeResult handleMessage(T body, MessageContext context);

    /**
     * 重试次数耗尽回调（子类可覆盖）
     * <p>
     * 默认记录错误日志，业务方可覆盖此方法实现兜底逻辑（如发送告警、人工补偿等）。
     * 在此回调中应完成所有必要的补偿操作，因为消息不会再被重试。
     * </p>
     *
     * <p>典型用法：
     * <pre>
     * {@literal @}Override
     * protected void onConsumeExhausted(MessageExt messageExt, Exception e) {
     *     // 发送告警通知
     *     alertService.send("消息消费失败: " + messageExt.getMsgId());
     *     // 记录到补偿表
     *     compensationRepository.save(messageExt);
     * }
     * </pre>
     * </p>
     *
     * @param messageExt 原始消息
     * @param e          消费异常
     */
    protected void onConsumeExhausted(MessageExt messageExt, Exception e) {
        log.error("[MQ-Consumer] 消息重试次数耗尽回调: msgId=" + messageExt.getMsgId() + ", topic=" + messageExt.getTopic()
                + ", reconsumeTimes=" + messageExt.getReconsumeTimes());
        log.error("[MQ-Consumer] 原始异常: " + e, e);
    }

    /**
     * 泛型安全的消息反序列化
     * <p>
     * 通过反射获取子类的泛型参数类型，构建 TypeReference 实现泛型安全的反序列化。
     * 避免 Jackson 泛型擦除导致的 ClassCastException。
     * </p>
     *
     * <p>反序列化原理：
     * <ol>
     *   <li>通过 getClass().getGenericSuperclass() 获取父类的泛型信息</li>
     *   <li>从 ParameterizedType 中提取实际类型参数（如 OrderDTO）</li>
     *   <li>构建自定义 TypeReference，返回 MQMessage&lt;T&gt; 的完整泛型类型</li>
     *   <li>使用 Jackson ObjectMapper 的 readValue() 方法进行泛型安全的反序列化</li>
     * </ol>
     * </p>
     *
     * <p>示例：
     * <pre>
     * // 子类定义：public class OrderConsumer extends AbstractMessageConsumer&lt;OrderDTO&gt;
     * // 泛型参数 T = OrderDTO
     * // 反序列化目标类型：MQMessage&lt;OrderDTO&gt;
     * MQMessage&lt;OrderDTO&gt; mqMessage = objectMapper.readValue(body, typeRef);
     * </pre>
     * </p>
     *
     * @param body JSON 字符串
     * @return 反序列化后的 MQMessage（包含完整的泛型类型信息）
     * @throws InstanceScaleException 反序列化失败时抛出
     */
    @SuppressWarnings("unchecked")
    private MQMessage<T> deserialize(String body) {
        try {
            Type superClass = getClass().getGenericSuperclass();
            if (superClass instanceof ParameterizedType pt) {
                Type actualType = pt.getActualTypeArguments()[0];
                log.trace("[MQ-Consumer] 反序列化目标类型: {}", actualType.getTypeName());
                TypeReference<MQMessage<T>> typeRef = new TypeReference<>() {
                    @Override
                    public Type getType() {
                        return new ParameterizedType() {
                            @Override
                            public Type[] getActualTypeArguments() {
                                return new Type[]{actualType};
                            }

                            @Override
                            public Type getRawType() {
                                return MQMessage.class;
                            }

                            @Override
                            public Type getOwnerType() {
                                return null;
                            }
                        };
                    }
                };
                return objectMapper.readValue(body, typeRef);
            }

            log.warn("[MQ-Consumer] 无法获取泛型类型，使用默认反序列化");
            return objectMapper.readValue(body, new TypeReference<>() {
            });
        } catch (Exception e) {
            log.error("[MQ-Consumer] 消息反序列化失败: bodyLength=" + body.length() + ", error=" + e, e);
            if (log.isDebugEnabled()) {
                log.info("[MQ-Consumer] 反序列化失败的消息体: {}", body);
            }
            throw new InstanceScaleException(MqErrorCode.DESERIALIZE_FAILED, "消息反序列化失败", e);
        }
    }

    /**
     * 构建消息上下文
     * <p>从 MessageExt 和 MQMessage 中提取元数据，构建 MessageContext。</p>
     */
    private MessageContext buildContext(MessageExt messageExt, MQMessage<T> mqMessage) {
        return MessageContext.builder()
                .msgId(messageExt.getMsgId())
                .messageId(mqMessage.getMessageId())
                .businessKey(mqMessage.getBusinessKey())
                .topic(messageExt.getTopic())
                .tag(messageExt.getTags())
                .reconsumeTimes(messageExt.getReconsumeTimes())
                .bornTimestamp(messageExt.getBornTimestamp())
                .storeTimestamp(messageExt.getStoreTimestamp())
                .queueId(messageExt.getQueueId())
                .queueOffset(messageExt.getQueueOffset())
                .properties(mqMessage.getProperties())
                .traceId(mqMessage.getTraceId())
                .build();
    }

    private String formatTimestamp(long timestamp) {
        return Instant.ofEpochMilli(timestamp)
                .atZone(ZoneId.of("UTC"))
                .format(TIME_FORMATTER);
    }
}
