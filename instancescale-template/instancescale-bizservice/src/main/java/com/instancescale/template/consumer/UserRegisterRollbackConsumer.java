package com.instancescale.template.consumer;

import com.instancescale.rocketmq.core.consumer.AbstractMessageConsumer;
import com.instancescale.rocketmq.core.consumer.MessageContext;
import com.instancescale.rocketmq.core.consumer.MessageHandler;
import com.instancescale.template.enums.UserStatusEnum;
import com.instancescale.template.mq.body.UserRegisterRollbackMqBody;
import com.instancescale.template.mq.constants.MqConstants;
import com.instancescale.template.persistence.po.UserPo;
import com.instancescale.template.service.domain.UserDomainService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 注册回滚消费者：把对应用户标记为冻结，阻止继续登录。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(
        topic = "${instancescale.rocketmq.topic-prefix}" + MqConstants.REGISTER_ROLLBACK_TOPIC_NAME,
        consumerGroup = "${instancescale.rocketmq.consumer-group-suffix}" + MqConstants.USER_REGISTER_ROLLBACK_CONSUMER,
        selectorExpression = MqConstants.UserRegisterTag.ROLLBACK
)
public class UserRegisterRollbackConsumer extends AbstractMessageConsumer<UserRegisterRollbackMqBody> {

    private final UserDomainService userDomainService;

    @Override
    protected MessageHandler.ConsumeResult handleMessage(UserRegisterRollbackMqBody body, MessageContext context) {
        if (body == null || !StringUtils.hasText(body.getUserNo())) {
            return MessageHandler.ConsumeResult.SUCCESS;
        }
        try {
            UserPo userPo = userDomainService.getByUserNo(body.getUserNo());
            if (userPo == null) {
                log.info("[UserRegisterRollback] 用户不存在，忽略: userNo={}", body.getUserNo());
                return MessageHandler.ConsumeResult.SUCCESS;
            }
            userPo.setStatus(UserStatusEnum.FROZEN);
            userDomainService.updateById(userPo);
            log.warn("[UserRegisterRollback] 用户已冻结: userNo={}, reason={}", body.getUserNo(), body.getReason());
            return MessageHandler.ConsumeResult.SUCCESS;
        } catch (Exception e) {
            log.error("[UserRegisterRollback] 处理失败: userNo={}", body.getUserNo(), e);
            return MessageHandler.ConsumeResult.RETRY;
        }
    }
}
