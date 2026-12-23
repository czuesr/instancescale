package com.instancescale.template.mq.body;

import lombok.Data;

/**
 * 用户注册失败后的回滚消息体。
 */
@Data
public class UserRegisterRollbackMqBody {

    private String userNo;

    private String reason;
}
