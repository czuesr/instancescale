package com.instancescale.template.consumer;

import com.instancescale.rocketmq.config.RocketMQProperties;
import com.instancescale.rocketmq.core.consumer.AbstractMessageConsumer;
import com.instancescale.rocketmq.core.consumer.MessageContext;
import com.instancescale.rocketmq.core.consumer.MessageHandler;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageTemplate;
import com.instancescale.template.mq.body.OrderCreatedMqBody;
import com.instancescale.template.mq.constants.MqConstants;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.springframework.stereotype.Component;

/**
 * 订单创建消费者。消费成功后确认本地消息，避免 30 分钟后被补偿任务标成 FAILED。
 */
@Slf4j
@Component
@RocketMQMessageListener(
        topic = "${instancescale.rocketmq.topic-prefix}" + MqConstants.ORDER_TOPIC_NAME,
        consumerGroup = "${instancescale.rocketmq.consumer-group-suffix}" + MqConstants.ORDER_CREATED_CONSUMER,
        selectorExpression = MqConstants.ORDER_CREATED_TAG
)
public class OrderCreatedConsumer extends AbstractMessageConsumer<OrderCreatedMqBody> {

    private final LocalMessageTemplate localMessageTemplate;
    private final RocketMQProperties rocketMQProperties;

    public OrderCreatedConsumer(LocalMessageTemplate localMessageTemplate, RocketMQProperties rocketMQProperties) {
        this.localMessageTemplate = localMessageTemplate;
        this.rocketMQProperties = rocketMQProperties;
    }

    @Override
    protected MessageHandler.ConsumeResult handleMessage(OrderCreatedMqBody body, MessageContext context) {
        log.debug("[OrderCreatedConsumer] 订单已创建: messageId={}, orderNo={}, userNo={}",
                body.getMessageId(), body.getOrderNo(), body.getUserNo());
        try {
            localMessageTemplate.complete(body.getMessageId(),
                    rocketMQProperties.resolveTopic(MqConstants.ORDER_TOPIC_NAME));
        } catch (Exception e) {
            log.warn("[OrderCreatedConsumer] 更新本地消息状态失败: orderNo={}", body.getOrderNo(), e);
            return MessageHandler.ConsumeResult.RETRY;
        }
        return MessageHandler.ConsumeResult.SUCCESS;
    }
}
