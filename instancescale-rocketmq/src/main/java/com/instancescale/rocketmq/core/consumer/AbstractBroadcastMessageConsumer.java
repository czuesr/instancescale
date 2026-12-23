package com.instancescale.rocketmq.core.consumer;

import com.instancescale.model.exception.InstanceScaleException;
import com.instancescale.rocketmq.config.RocketMQProperties;
import com.instancescale.rocketmq.core.message.MQMessage;
import com.instancescale.rocketmq.errorcode.MqErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.common.message.MessageExt;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.beans.factory.annotation.Autowired;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;

/**
 * 广播模式消息消费者抽象基类
 * <p>
 * 适用于广播消费模式（每个消费者实例都会收到消息），如配置同步、缓存刷新等场景。
 * 与 {@link AbstractMessageConsumer} 不同，广播模式不支持重试和幂等。
 * </p>
 *
 * <p>广播模式特点：
 * <ul>
 *   <li>每个消费者实例都会收到消息的完整副本（区别于集群模式的负载均衡）</li>
 *   <li>不支持重试（消费失败消息直接丢弃，由 onError 回调处理）</li>
 *   <li>不支持幂等（每个实例独立消费，无需分布式锁）</li>
 *   <li>适用于对消息丢失不敏感但要求实时性的场景</li>
 * </ul>
 * </p>
 *
 * <p>使用场景：
 * <ul>
 *   <li>配置中心变更 -> 广播通知所有实例刷新配置</li>
 *   <li>缓存失效 -> 广播通知所有实例清除本地缓存</li>
 *   <li>灰度发布 -> 广播通知所有实例切换版本</li>
 * </ul>
 * </p>
 *
 * <p>与集群模式的区别：
 * <ul>
 *   <li>集群模式：消息只被一个实例消费（负载均衡），支持重试和幂等</li>
 *   <li>广播模式：消息被所有实例消费（广播），不支持重试和幂等</li>
 * </ul>
 * </p>
 *
 * @param <T> 消息体类型
 */
@Slf4j
public abstract class AbstractBroadcastMessageConsumer<T> implements RocketMQListener<MessageExt> {

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected RocketMQProperties properties;

    /**
     * 消息接收入口（广播模式）
     * <p>反序列化消息体并调用子类的 handleMessage 方法。</p>
     */
    @Override
    public void onMessage(MessageExt messageExt) {
        String msgId = messageExt.getMsgId();
        String topic = messageExt.getTopic();
        String tags = messageExt.getTags();
        log.info("[MQ-Broadcast] 收到广播消息: topic={}, tags={}, msgId={}", topic, tags, msgId);
        try {
            // 反序列化消息体
            String body = new String(messageExt.getBody(), StandardCharsets.UTF_8);
            MQMessage<T> mqMessage = deserialize(body);
            MessageContext context = buildContext(messageExt, mqMessage);
            // 执行业务处理
            handleMessage(mqMessage.getBody(), context);
            log.info("[MQ-Broadcast] 广播消息处理完成: messageId={}", mqMessage.getMessageId());
        } catch (Exception e) {
            log.error("[MQ-Broadcast] 广播消息处理失败: msgId=" + msgId + ", error=" + e, e);
            onError(messageExt, e);
        }
    }

    /**
     * 业务消息处理方法（子类实现）
     *
     * @param body    消息体
     * @param context 消息上下文
     */
    protected abstract void handleMessage(T body, MessageContext context);

    /**
     * 错误回调（子类可覆盖）
     *
     * @param messageExt 原始消息
     * @param e          异常
     */
    protected void onError(MessageExt messageExt, Exception e) {
    }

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
            return objectMapper.readValue(body, new TypeReference<>() {});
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
