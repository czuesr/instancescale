package com.instancescale.template.consumer;

import com.instancescale.rocketmq.config.RocketMQProperties;
import com.instancescale.rocketmq.core.message.MQMessage;
import com.instancescale.rocketmq.core.consumer.AbstractMessageConsumer;
import com.instancescale.rocketmq.core.consumer.MessageContext;
import com.instancescale.rocketmq.core.consumer.MessageHandler;
import com.instancescale.rocketmq.core.producer.MessageProducer;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageTemplate;
import com.instancescale.template.mq.body.UserRegisterMqBody;
import com.instancescale.template.mq.body.UserRegisterRollbackMqBody;
import com.instancescale.template.mq.constants.MqConstants;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.springframework.stereotype.Component;

/**
 * 用户注册消息消费者。
 * <p>消费注册事件并维护本地消息状态，永久失败时投递回滚消息；不负责用户落库。</p>
 */
@Slf4j
@Component
@RocketMQMessageListener(
        topic = "${instancescale.rocketmq.topic-prefix}" + MqConstants.REGISTER_TOPIC_NAME,
        consumerGroup = "${instancescale.rocketmq.consumer-group-suffix}" + MqConstants.REGISTER_CONSUMER,
        selectorExpression = MqConstants.UserRegisterTag.REGISTER
)
public class UserRegisterConsumer extends AbstractMessageConsumer<UserRegisterMqBody> {

    private final LocalMessageTemplate localMessageTemplate;
    private final MessageProducer messageProducer;
    private final RocketMQProperties rocketMQProperties;

    public UserRegisterConsumer(LocalMessageTemplate localMessageTemplate,
                                MessageProducer messageProducer, RocketMQProperties rocketMQProperties) {
        this.localMessageTemplate = localMessageTemplate;
        this.messageProducer = messageProducer;
        this.rocketMQProperties = rocketMQProperties;
    }

    @Override
    protected MessageHandler.ConsumeResult handleMessage(UserRegisterMqBody body, MessageContext context) {
        log.info("[UserRegisterConsumer] 用户注册成功: messageId={}, userNo={}, nickname={}, registerTime={}", body.getMessageId(),
                body.getUserNo(), body.getNickname(), body.getRegisterTime());

        try {
            doBusinessLogic(body);
        } catch (PermanentFailureException e) {
            log.error("[UserRegisterConsumer] 业务永久失败: id = {}, userNo={}, reason={}", body.getMessageId(),
                    body.getUserNo(), e.getMessage());
            markFailed(body.getMessageId(), e.getMessage());
            sendRollbackMessage(body.getUserNo(), e.getMessage());
            return MessageHandler.ConsumeResult.SUCCESS;
        } catch (Exception e) {
            log.error("[UserRegisterConsumer] 系统异常, 触发重试: userNo={}", body.getUserNo(), e);
            return MessageHandler.ConsumeResult.RETRY;
        }

        try {
            localMessageTemplate.complete(body.getMessageId(), rocketMQProperties.resolveTopic(MqConstants.REGISTER_TOPIC_NAME));
        } catch (Exception e) {
            log.warn("[UserRegisterConsumer] 更新消息状态失败，触发重试: userNo={}", body.getUserNo(), e);
            return MessageHandler.ConsumeResult.RETRY;
        }
        return MessageHandler.ConsumeResult.SUCCESS;
    }

    private void doBusinessLogic(UserRegisterMqBody body) {
        // 用户已在注册事务中落库。这里承接注册后的异步动作，例如开通默认配额。
        // 业务校验失败时抛出 PermanentFailureException，由上层发回滚消息并冻结账号。
        log.info("[UserRegisterConsumer] 业务处理完成: userNo={}", body.getUserNo());
    }

    private void markFailed(String messageId, String reason) {
        try {
            localMessageTemplate.fail(messageId, rocketMQProperties.resolveTopic(MqConstants.REGISTER_TOPIC_NAME), reason);
            log.info("[UserRegisterConsumer] 消息已标记 FAILED: messageId={}", messageId);
        } catch (Exception e) {
            log.warn("[UserRegisterConsumer] 标记 FAILED 失败(补偿任务会兜底): id={}", messageId, e);
        }
    }

    private void sendRollbackMessage(String userNo, String reason) {
        try {
            UserRegisterRollbackMqBody rollbackBody = new UserRegisterRollbackMqBody();
            rollbackBody.setUserNo(userNo);
            rollbackBody.setReason(reason);
            MQMessage<UserRegisterRollbackMqBody> message = MQMessage.of(rollbackBody, userNo);
            messageProducer.send(
                    rocketMQProperties.resolveTopic(MqConstants.REGISTER_ROLLBACK_TOPIC_NAME),
                    MqConstants.UserRegisterTag.ROLLBACK,
                    message
            );
            log.info("[UserRegisterConsumer] 回滚消息已发送: userNo={}", userNo);
        } catch (Exception e) {
            log.error("[UserRegisterConsumer] 回滚消息发送失败: userNo={}", userNo, e);
        }
    }

    private static class PermanentFailureException extends RuntimeException {
        public PermanentFailureException(String message) {
            super(message);
        }
    }
}
