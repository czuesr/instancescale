package com.instancescale.template.mq.body;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * 用户注册消息体。
 * <p>
 * 通过 RocketMQ 发送给下游消费者处理注册后续业务。
 * </p>
 */
@Data
public class UserRegisterMqBody {

    private String messageId;

    private String userNo;

    private String nickname;

    private OffsetDateTime registerTime;
}
