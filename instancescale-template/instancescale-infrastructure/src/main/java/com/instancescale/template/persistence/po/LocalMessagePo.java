package com.instancescale.template.persistence.po;

import com.baomidou.mybatisplus.annotation.TableName;
import com.instancescale.model.po.impl.BasePo;
import com.instancescale.rocketmq.enums.LocalMessageStatusEnum;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.OffsetDateTime;

/**
 * 本地消息表持久化对象。
 * <p>映射 {@code local_message}，供模板实现 {@code LocalMessageRepository}。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("local_message")
public class LocalMessagePo extends BasePo {

    private String messageId;
    private String businessKey;
    private String messageBody;
    private String bodyClassName;
    private String topic;
    private String tag;
    private LocalMessageStatusEnum status;
    private Integer retryCount;
    private Integer maxRetries;
    private String errorMessage;
    private OffsetDateTime lastSendTime;
    private OffsetDateTime nextRetryTime;
}
