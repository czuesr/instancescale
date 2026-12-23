package com.instancescale.userlog.mq.body;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.instancescale.model.mq.BaseMqBody;
import com.instancescale.userlog.model.UserActionLog;
import com.instancescale.userlog.model.UserActionLogMessage;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;

/**
 * RocketMQ 消息体包装类
 * ============================================================
 * 继承 BaseMqBody，是 RocketMQ 实际传输的消息体结构。
 * 与 UserActionLogMessage 的区别：
 * - UserActionLogMessage 是框架层的消息信封（用于 Sender 接口）
 * - UserLogMqBody 是 MQ 层的消息体（用于 RocketMQ 传输）
 *
 * 消息转换链路：
 * UserActionLogMessage → UserLogMqBody.from() → MQMessage<UserLogMqBody> → RocketMQ
 *
 * 设计要点：
 * - @JsonIgnoreProperties(ignoreUnknown=true) 确保反序列化兼容性
 *   （消费端可能使用不同的 POJO 版本，忽略多余字段不会报错）
 * - 继承 BaseMqBody 以复用基础 MQ 消息结构（如 header、traceId 等）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class UserLogMqBody extends BaseMqBody {
    @Serial
    private static final long serialVersionUID = 1L;

    /** 来源微服务名称（冗余存储，消费端可直接读取） */
    private String sourceService;

    /** 用户操作日志核心数据 */
    private UserActionLog logData;

    /**
     * 工厂方法：从 UserActionLogMessage 转换为 MQ 消息体
     *
     * @param message 用户操作日志消息信封
     * @return MQ 传输用的消息体，message 为 null 时返回 null
     */
    public static UserLogMqBody from(UserActionLogMessage message) {
        if (message == null) {
            return null;
        }
        return UserLogMqBody.builder()
                .sourceService(message.getSourceService())
                .logData(message.getLogData())
                .build();
    }
}