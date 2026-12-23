package com.instancescale.template.consumer;

import com.instancescale.rocketmq.core.consumer.AbstractMessageConsumer;
import com.instancescale.rocketmq.core.consumer.MessageContext;
import com.instancescale.rocketmq.core.consumer.MessageHandler;
import com.instancescale.template.mq.constants.MqConstants;
import com.instancescale.template.persistence.mapper.UserActionLogPoMapper;
import com.instancescale.template.persistence.po.UserActionLogPo;
import com.instancescale.userlog.model.UserActionLog;
import com.instancescale.userlog.mq.body.UserLogMqBody;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * 用户操作日志消费者：落库到 {@code template_user_action_log}。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "instancescale.userlog.consumer", name = "enabled", havingValue = "true", matchIfMissing = true)
@RocketMQMessageListener(
        topic = "${instancescale.rocketmq.topic-prefix}" + MqConstants.USER_LOG_TOPIC_NAME,
        consumerGroup = "${instancescale.rocketmq.consumer-group-suffix}" + MqConstants.USER_LOG_CONSUMER,
        selectorExpression = "*"
)
public class UserActionLogConsumer extends AbstractMessageConsumer<UserLogMqBody> {

    private final UserActionLogPoMapper userActionLogPoMapper;

    @Override
    protected MessageHandler.ConsumeResult handleMessage(UserLogMqBody body, MessageContext context) {
        try {
            UserActionLog logData = body == null ? null : body.getLogData();
            if (logData == null) {
                return MessageHandler.ConsumeResult.SUCCESS;
            }
            UserActionLogPo po = new UserActionLogPo();
            po.setLogId(StringUtils.hasText(logData.getLogId())
                    ? logData.getLogId()
                    : java.util.UUID.randomUUID().toString().replace("-", ""));
            po.setUserNo(logData.getUserNo());
            po.setActionType(logData.getActionType() == null ? null : logData.getActionType().name());
            po.setActionDesc(trim(logData.getActionDesc(), 256));
            po.setModule(trim(logData.getModule(), 64));
            po.setRequestUrl(trim(logData.getRequestUrl(), 512));
            po.setRequestMethod(trim(logData.getRequestMethod(), 16));
            po.setClientIp(trim(logData.getClientIp(), 64));
            po.setSuccess(logData.getSuccess());
            po.setDuration(logData.getDuration());
            po.setTraceId(trim(logData.getTraceId(), 128));
            if (logData.getActionTime() != null) {
                po.setCreateTime(logData.getActionTime().atOffset(ZoneOffset.UTC));
            } else {
                po.setCreateTime(OffsetDateTime.now(ZoneOffset.UTC));
            }
            userActionLogPoMapper.insert(po);
            log.debug("[UserActionLog] persisted logId={}, userNo={}", po.getLogId(), po.getUserNo());
            return MessageHandler.ConsumeResult.SUCCESS;
        } catch (Exception e) {
            if (isDuplicate(e)) {
                log.debug("[UserActionLog] duplicate log ignored");
                return MessageHandler.ConsumeResult.SUCCESS;
            }
            log.error("[UserActionLog] consume error: {}", e.getMessage(), e);
            return MessageHandler.ConsumeResult.RETRY;
        }
    }

    private static boolean isDuplicate(Throwable error) {
        Throwable current = error;
        while (current != null) {
            String name = current.getClass().getName();
            if (name.endsWith("DuplicateKeyException")
                    || (current.getMessage() != null && current.getMessage().contains("duplicate key"))) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static String trim(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
