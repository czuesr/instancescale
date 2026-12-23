package com.instancescale.userlog.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户操作日志 MQ 消息信封
 * ============================================================
 * 在 UserActionLog 外层包装的 MQ 消息体，增加消息级别的元数据。
 * 与 UserActionLog 的关系：
 *   UserActionLogMessage（消息信封）→ UserActionLog（实际日志数据）
 *
 * 消息信封的作用：
 * 1. messageId: MQ 消息唯一标识，用于消息去重和追踪
 * 2. createTime: 消息创建时间，用于监控消息延迟
 * 3. sourceService: 来源服务冗余，便于消费者快速过滤
 *
 * 消息流转路径：
 * UserLogAspect.recordLog() → UserActionLogMessage.of() → UserLogSender.send()
 *   → MQTemplate.sendAsync() → RocketMQ Broker → Consumer 消费
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserActionLogMessage implements Serializable {

    private static final long serialVersionUID = 1L;

    /** MQ 消息唯一标识（UUID，去掉横线），用于消息追踪和去重 */
    private String messageId;

    /** 消息创建时间，可用于监控 MQ 投递延迟 */
    private LocalDateTime createTime;

    /** 来源微服务名称（冗余存储，便于消费端快速过滤） */
    private String sourceService;

    /** 实际的用户操作日志数据 */
    private UserActionLog logData;

    /**
     * 工厂方法：从 UserActionLog 构建 MQ 消息
     * 自动生成 messageId 和 createTime，简化调用方代码。
     *
     * @param log           用户操作日志数据
     * @param sourceService 来源服务名称
     * @return 封装好的 MQ 消息
     */
    public static UserActionLogMessage of(UserActionLog log, String sourceService) {
        return UserActionLogMessage.builder()
                .messageId(java.util.UUID.randomUUID().toString().replace("-", ""))
                .createTime(LocalDateTime.now(java.time.ZoneOffset.UTC))
                .sourceService(sourceService)
                .logData(log)
                .build();
    }
}