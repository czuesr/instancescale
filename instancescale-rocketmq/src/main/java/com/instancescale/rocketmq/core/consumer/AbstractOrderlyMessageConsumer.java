package com.instancescale.rocketmq.core.consumer;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.instancescale.model.exception.InstanceScaleException;
import com.instancescale.rocketmq.config.RocketMQProperties;
import com.instancescale.rocketmq.core.message.MQMessage;
import com.instancescale.rocketmq.errorcode.MqErrorCode;
import com.instancescale.rocketmq.idempotent.IdempotentStrategy;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.common.message.MessageExt;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.beans.factory.annotation.Autowired;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;

/**
 * 顺序消息消费者抽象基类
 * <p>
 * 保证同一队列内的消息按顺序消费。消费失败时暂停一段时间后重试，
 * 避免因频繁重试导致队列阻塞。
 * </p>
 *
 * <p>顺序消费特点：
 * <ul>
 *   <li>同一队列内的消息严格按顺序处理</li>
 *   <li>消费失败时暂停一段时间（suspendTimeMillis）后重试</li>
 *   <li>支持幂等检查（与普通消费者一致）</li>
 *   <li>暂停策略避免因频繁重试导致队列阻塞</li>
 * </ul>
 * </p>
 *
 * <p>使用场景：订单状态变更、数据库 Binlog 同步等需要严格顺序的场景。</p>
 *
 * @param <T> 消息体类型
 */
@Slf4j
public abstract class AbstractOrderlyMessageConsumer<T> implements RocketMQListener<MessageExt> {
    private static final DateTimeFormatter THE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss,SSS");
    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired(required = false)
    protected IdempotentStrategy idempotentStrategy;

    @Autowired
    protected RocketMQProperties properties;

    /**
     * 是否启用幂等检查
     */
    protected boolean enableIdempotent() {
        return properties.getIdempotent().isEnabled() && idempotentStrategy != null;
    }

    /**
     * 获取幂等 key（子类可覆盖）
     */
    protected String getIdempotentKey(MQMessage<?> message, MessageContext context) {
        return message.getMessageId();
    }

    /**
     * 获取暂停时间（毫秒）
     * <p>顺序消费失败时暂停的时间，避免频繁重试导致队列阻塞。</p>
     */
    protected long getSuspendTimeMillis() {
        return properties.getConsumer().getSuspendTimeMillis();
    }

    /**
     * 消息接收入口（顺序消费模式）
     */
    @Override
    public void onMessage(MessageExt messageExt) {
        String msgId = messageExt.getMsgId();
        String topic = messageExt.getTopic();
        int queueId = messageExt.getQueueId();
        log.info("[MQ-Orderly] 收到顺序消息: topic={}, queueId={}, msgId={}", topic, queueId, msgId);

        try {
            // 反序列化消息体
            String body = new String(messageExt.getBody(), StandardCharsets.UTF_8);
            MQMessage<T> mqMessage = deserialize(body);
            MessageContext context = buildContext(messageExt, mqMessage);

            // 幂等检查（可选）
            if (enableIdempotent()) {
                String idempotentKey = getIdempotentKey(mqMessage, context);
                if (!tryConsumeWithIdempotent(idempotentKey, mqMessage, context)) {
                    return;
                }
            } else {
                doHandleMessage(mqMessage, context);
            }

        } catch (InstanceScaleException e) {
            log.error("[MQ-Orderly] 顺序消息处理失败: msgId=" + msgId + ", error=" + e, e);
            handleOrderlyFailure(messageExt);
            throw e;
        } catch (Exception e) {
            log.error("[MQ-Orderly] 顺序消息处理异常: msgId=" + msgId + ", error=" + e, e);
            handleOrderlyFailure(messageExt);
            throw new InstanceScaleException(MqErrorCode.CONSUME_FAILED, "顺序消息消费失败", e);
        }
    }

    /**
     * 带幂等检查的顺序消息消费
     */
    private boolean tryConsumeWithIdempotent(String idempotentKey, MQMessage<T> message, MessageContext context) {
        long consumingExpire = properties.getIdempotent().getConsumingExpireSeconds();
        long expireSeconds = properties.getIdempotent().getExpireSeconds();

        if (idempotentStrategy.tryMarkConsuming(idempotentKey, consumingExpire)) {
            if (idempotentStrategy.isConsumed(idempotentKey)) {
                log.info("[MQ-Orderly] 消息已消费，跳过: messageId={}", message.getMessageId());
                return false;
            }
            log.info("[MQ-Orderly] 消息正在消费中，稍后重试: messageId={}", message.getMessageId());
            throw new InstanceScaleException(MqErrorCode.IDEMPOTENT_CHECK_FAILED, "消息正在消费中");
        }

        log.info("[MQ-Consumer] 幂等检查成功: idempotentKey={}", idempotentKey);
        try {
            doHandleMessage(message, context);
            idempotentStrategy.markConsumed(idempotentKey, expireSeconds);
            return true;
        } catch (Exception e) {
            idempotentStrategy.markFailed(idempotentKey);
            throw e;
        }
    }

    /**
     * 执行业务消息处理
     */
    private void doHandleMessage(MQMessage<T> message, MessageContext context) {
        MessageHandler.ConsumeResult result = handleMessage(message.getBody(), context);
        switch (result) {
            case SUCCESS:
                log.info("[MQ-Orderly] 顺序消息消费成功: messageId={}", message.getMessageId());
                break;
            case RETRY:
                log.warn("[MQ-Orderly] 顺序消息需要重试: messageId={}", message.getMessageId());
                throw new InstanceScaleException(MqErrorCode.CONSUME_FAILED, "顺序消息消费需要重试");
            case FAIL:
                log.error("[MQ-Orderly] 顺序消息消费失败（不重试）: messageId={}", message.getMessageId());
                break;
        }
    }

    /**
     * 顺序消费失败时暂停一段时间
     * <p>
     * 避免因频繁重试导致队列阻塞，暂停后 RocketMQ 会重新投递消息。
     * 暂停时间由 instancescale.rocketmq.consumer.suspend-time-millis 配置（默认 1000ms）。
     * </p>
     *
     * <p>暂停策略：
     * <ul>
     *   <li>暂停期间当前队列的消费暂停，其他队列不受影响</li>
     *   <li>暂停结束后 RocketMQ 重新投递消息，重新消费</li>
     *   <li>暂停时间不宜过长，否则会影响消费吞吐量</li>
     * </ul>
     * </p>
     *
     * @param messageExt RocketMQ 原始消息
     */
    protected void handleOrderlyFailure(MessageExt messageExt) {
        long suspendTime = getSuspendTimeMillis();
        if (suspendTime > 0) {
            log.warn("[MQ-Orderly] 顺序消费失败，暂停 {}ms 后重试: msgId={}", suspendTime, messageExt.getMsgId());
            try {
                Thread.sleep(suspendTime);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /**
     * 业务消息处理方法（子类实现）
     */
    protected abstract MessageHandler.ConsumeResult handleMessage(T body, MessageContext context);

    /**
     * 泛型安全的消息反序列化
     */
    @SuppressWarnings("unchecked")
    private MQMessage<T> deserialize(String body) {
        try {
            Type superClass = getClass().getGenericSuperclass();
            if (superClass instanceof ParameterizedType pt) {
                Type actualType = pt.getActualTypeArguments()[0];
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
            return objectMapper.readValue(body, new TypeReference<>() {
            });
        } catch (Exception e) {
            throw new InstanceScaleException(MqErrorCode.DESERIALIZE_FAILED, "消息反序列化失败", e);
        }
    }

    /**
     * 构建消息上下文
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
}
