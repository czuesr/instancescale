package com.instancescale.rocketmq.template.localmessage.entity;

import com.instancescale.rocketmq.enums.LocalMessageStatusEnum;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * 本地消息表实体
 * <p>
 * 本地消息表模式的核心实体，存储在业务数据库中，与业务操作在同一个事务内提交。
 * 确保"业务操作 + 消息保存"的原子性，后续由定时任务将消息中继到 MQ。
 * </p>
 *
 * <p>状态流转：
 * <pre>
 * PENDING --[RelayTask]--> SENT --[消费确认]--> COMPLETED
 * PENDING --[重试耗尽]--> FAILED
 * SENT    --[超时未确认]--> FAILED（补偿任务）
 * </pre>
 * </p>
 *
 * <p>字段说明：
 * <ul>
 *   <li>messageId - 全局唯一消息 ID（业务层生成的 UUID）</li>
 *   <li>businessKey - 业务键（用于幂等和回查，如订单号）</li>
 *   <li>messageBody - 消息体 JSON 字符串（通过 LocalMessageSerializer 序列化）</li>
 *   <li>bodyClassName - 消息体全限定类名（反序列化时用于还原原始类型）</li>
 *   <li>topic - 目标 Topic（RocketMQ 消息投递目标）</li>
 *   <li>tag - 目标 Tag（用于消息过滤）</li>
 *   <li>status - 消息状态（PENDING/SENT/COMPLETED/FAILED）</li>
 *   <li>retryCount - 已重试次数（每次 RelayTask 发送失败时递增）</li>
 *   <li>maxRetries - 最大重试次数（超过后标记为 FAILED）</li>
 *   <li>lastSendTime - 最后发送时间（每次发送时更新）</li>
 *   <li>nextRetryTime - 下次重试时间（指数退避计算得出）</li>
 *   <li>errorMessage - 错误信息（记录最后一次失败原因）</li>
 * </ul>
 * </p>
 *
 * <p>使用场景：
 * <ul>
 *   <li>业务操作在同一事务内保存 LocalMessage</li>
 *   <li>RelayTask 定时扫描 PENDING 消息并发送到 MQ</li>
 *   <li>消费确认后标记为 COMPLETED</li>
 *   <li>补偿任务将卡住的消息标记为 FAILED</li>
 * </ul>
 * </p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LocalMessage {

    /** 全局唯一消息 ID */
    private String messageId;

    /** 业务键（用于幂等和回查） */
    private String businessKey;

    /** 消息体 JSON 字符串 */
    private String messageBody;

    /** 消息体全限定类名（反序列化时用于还原原始类型） */
    private String bodyClassName;

    /** 目标 Topic */
    private String topic;

    /** 目标 Tag */
    private String tag;

    /** 消息状态: PENDING(待发送), SENT(已发送), COMPLETED(已完成), FAILED(发送失败) */
    private LocalMessageStatusEnum status;

    /** 已重试次数 */
    private Integer retryCount;

    /** 最大重试次数（超过后标记为 FAILED） */
    private Integer maxRetries;

    /** 最后发送时间 */
    private OffsetDateTime lastSendTime;

    /** 下次重试时间（指数退避计算得出） */
    private OffsetDateTime nextRetryTime;

    /** 错误信息（记录最后一次失败原因） */
    private String errorMessage;
}
