package com.instancescale.rocketmq.core.producer;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.instancescale.model.exception.InstanceScaleException;
import com.instancescale.rocketmq.config.RocketMQProperties;
import com.instancescale.rocketmq.core.message.MQMessage;
import com.instancescale.rocketmq.core.message.MQMessageThreadContextFiller;
import com.instancescale.rocketmq.core.message.MQSendResult;
import com.instancescale.rocketmq.errorcode.MqErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
/**
 * 批量消息生产者实现
 * <p>
 * 提供批量消息发送能力，支持将多条消息一次性发送到 Broker，提高吞吐量。
 * 内部自动分批处理，避免单批消息过大导致 Broker 拒绝。
 * </p>
 *
 * <p>批量发送流程：
 * <pre>
 * sendBatch(topic, messages)
 *   -> 为每条消息填充线程上下文
 *   -> splitBatch() 分批（按数量和大小）
 *   -> 逐批发送（syncSend）
 *   -> 收集所有发送结果
 * </pre>
 * </p>
 *
 * <p>分批策略：
 * <ul>
 *   <li>按数量分批：每批最多 100 条消息（DEFAULT_BATCH_SIZE）</li>
 *   <li>按大小分批：每批最多 4MB（MAX_BATCH_SIZE_BYTES）</li>
 *   <li>两个条件同时满足时才分批（取较小值）</li>
 * </ul>
 * </p>
 *
 * <p>注意事项：
 * <ul>
 *   <li>RocketMQ 批量发送要求所有消息的 Topic 相同</li>
 *   <li>批量发送失败时，该批次所有消息的发送结果均为失败</li>
 *   <li>单批消息大小超过 4MB 时，Broker 可能拒绝接收</li>
 * </ul>
 * </p>
 */
@Slf4j
public class BatchMessageProducer {
    /** RocketMQ 模板，用于实际发送消息 */
    private final RocketMQTemplate rocketMQTemplate;
    /** Jackson 对象映射器，用于消息体 JSON 序列化 */
    private final ObjectMapper objectMapper;
    /** RocketMQ 配置属性（超时时间等） */
    private final RocketMQProperties properties;
    /** 默认每批消息数量上限 */
    private static final int DEFAULT_BATCH_SIZE = 100;
    /** 每批消息大小上限（4MB），超过此值 Broker 可能拒绝接收 */
    private static final int MAX_BATCH_SIZE_BYTES = 4 * 1024 * 1024;

    public BatchMessageProducer(RocketMQTemplate rocketMQTemplate,
                                ObjectMapper objectMapper,
                                RocketMQProperties properties) {
        this.rocketMQTemplate = rocketMQTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public <T> List<MQSendResult> sendBatch(String topic, Collection<MQMessage<T>> messages) {
        return sendBatch(topic, null, messages);
    }

    /**
     * 批量发送消息（带 tag）
     * <p>完整的批量发送流程：填充上下文 -> 分批 -> 逐批发送 -> 收集结果。</p>
     *
     * <p>发送流程：
     * <ol>
     *   <li>为每条消息填充线程上下文（UserContext/AdminContext）</li>
     *   <li>调用 splitBatch() 按数量和大小分批</li>
     *   <li>逐批调用 rocketMQTemplate.syncSend() 发送</li>
     *   <li>每批成功：构建 MQSendResult 并添加到结果列表</li>
     *   <li>每批失败：为该批次每条消息构建失败结果</li>
     * </ol>
     * </p>
     *
     * <p>错误处理：
     * <ul>
     *   <li>单批发送失败不影响其他批次</li>
     *   <li>失败批次的所有消息结果均为失败（errorMessage 记录失败原因）</li>
     *   <li>空消息列表直接返回空结果</li>
     * </ul>
     * </p>
     *
     * @param topic    目标 Topic
     * @param tag      消息 Tag（可为 null）
     * @param messages 消息集合
     * @param <T>      消息体类型
     * @return 所有消息的发送结果列表
     */
    public <T> List<MQSendResult> sendBatch(String topic, String tag, Collection<MQMessage<T>> messages) {
        if (messages == null || messages.isEmpty()) {
            return List.of();
        }
        for (MQMessage<T> m : messages) {
            MQMessageThreadContextFiller.fillIfAbsent(m);
        }
        String destination = buildDestination(topic, tag);
        List<MQSendResult> results = new ArrayList<>();
        List<List<MQMessage<T>>> batches = splitBatch(new ArrayList<>(messages), DEFAULT_BATCH_SIZE);

        for (List<MQMessage<T>> batch : batches) {
            try {
                List<Message<String>> springMessages = batch.stream()
                        .map(this::buildSpringMessage)
                        .toList();
                log.info("[MQ] 批量发送消息: destination={}, batchSize={}", destination, batch.size());
                SendResult sendResult = rocketMQTemplate.syncSend(destination, springMessages,
                        properties.getProducer().getSendTimeout());
                MQSendResult result = MQSendResult.from(sendResult, batch.get(batch.size() - 1).getMessageId());
                results.add(result);
                log.info("[MQ] 批量消息发送成功: destination={}, batchSize={}, msgId={}",
                        destination, batch.size(), sendResult.getMsgId());
            } catch (Exception e) {
                log.error("[MQ] 批量消息发送失败: destination=" + destination + ", batchSize=" + batch.size() + ", error=" + e, e);
                for (MQMessage<T> msg : batch) {
                    results.add(MQSendResult.fail(msg.getMessageId(), e.getMessage()));
                }
            }
        }
        return results;
    }

    /**
     * 消息分批
     * <p>
     * 将消息列表按数量和大小分批，确保每批不超过 DEFAULT_BATCH_SIZE 条消息
     * 且不超过 MAX_BATCH_SIZE_BYTES 大小。
     * </p>
     *
     * <p>分批逻辑：
     * <ul>
     *   <li>遍历所有消息，累加每条消息的估计大小</li>
     *   <li>当当前批次大小 + 新消息大小 > MAX_BATCH_SIZE_BYTES 时，提交当前批次</li>
     *   <li>当当前批次数量 >= DEFAULT_BATCH_SIZE 时，提交当前批次</li>
     *   <li>处理完所有消息后，提交最后一批（如果非空）</li>
     * </ul>
     * </p>
     *
     * @param messages  消息列表
     * @param batchSize 每批数量上限
     * @param <T>       消息体类型
     * @return 分批后的消息列表
     */
    private <T> List<List<MQMessage<T>>> splitBatch(List<MQMessage<T>> messages, int batchSize) {
        List<List<MQMessage<T>>> batches = new ArrayList<>();
        List<MQMessage<T>> currentBatch = new ArrayList<>();
        int currentSize = 0;
        for (MQMessage<T> message : messages) {
            int messageSize = estimateSize(message);
            if (currentSize + messageSize > MAX_BATCH_SIZE_BYTES && !currentBatch.isEmpty()) {
                batches.add(currentBatch);
                currentBatch = new ArrayList<>();
                currentSize = 0;
            }
            if (currentBatch.size() >= batchSize) {
                batches.add(currentBatch);
                currentBatch = new ArrayList<>();
                currentSize = 0;
            }
            currentBatch.add(message);
            currentSize += messageSize;
        }
        if (!currentBatch.isEmpty()) {
            batches.add(currentBatch);
        }
        return batches;
    }

    /**
     * 估算消息大小（字节）
     * <p>通过 Jackson 将消息序列化为字节数组，获取其长度。</p>
     *
     * <p>注意：此方法会序列化整个消息体，有一定性能开销。
     * 估算结果用于分批决策，不需要精确值。</p>
     *
     * @param message MQ 消息对象
     * @param <T>     消息体类型
     * @return 估计的消息大小（字节），序列化失败时返回 1024
     */
    private <T> int estimateSize(MQMessage<T> message) {
        try {
            return objectMapper.writeValueAsBytes(message).length;
        } catch (JacksonException e) {
            return 1024;
        }
    }

    private String buildDestination(String topic, String tag) {
        if (StringUtils.hasText(tag)) {
            return topic + ":" + tag;
        }
        return topic;
    }

    private <T> Message<String> buildSpringMessage(MQMessage<T> message) {
        MQMessageThreadContextFiller.fillIfAbsent(message);
        try {
            String payload = objectMapper.writeValueAsString(message);
            return MessageBuilder.withPayload(payload)
                    .setHeader("KEYS", message.getBusinessKey())
                    .setHeader("messageId", message.getMessageId())
                    .build();
        } catch (JacksonException e) {
            throw new InstanceScaleException(MqErrorCode.SERIALIZE_FAILED, "消息序列化失败", e);
        }
    }
}
