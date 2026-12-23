package com.instancescale.rocketmq.core.consumer;

import lombok.Builder;
import lombok.Data;

import java.util.Map;

/**
 * 消息上下文
 * <p>
 * 封装消息消费时的完整上下文信息，由消费者框架在反序列化消息后构建。
 * 业务方通过此上下文获取消息的元数据，用于日志记录、监控、重试决策等。
 * </p>
 *
 * <p>字段说明：
 * <ul>
 *   <li>msgId - Broker 分配的消息 ID（RocketMQ 内部 ID，用于消息查询）</li>
 *   <li>messageId - 业务消息 ID（在 MQMessage 中生成的 UUID，用于业务层关联）</li>
 *   <li>businessKey - 业务键（用于幂等去重和事务回查，如订单号）</li>
 *   <li>topic - 消息 Topic（RocketMQ 投递目标）</li>
 *   <li>tag - 消息 Tag（用于消息过滤）</li>
 *   <li>reconsumeTimes - 当前重试次数（0 表示首次消费，递增表示重试）</li>
 *   <li>bornTimestamp - 消息创建时间戳（毫秒，用于计算消息年龄）</li>
 *   <li>storeTimestamp - 消息存储时间戳（毫秒，Broker 写入时间）</li>
 *   <li>queueId - 消息队列 ID（RocketMQ 按 Topic 分多个队列）</li>
 *   <li>queueOffset - 消息在队列中的偏移量（用于消息回溯和定位）</li>
 *   <li>properties - 扩展属性（自定义 KV 对）</li>
 *   <li>traceId - 分布式链路追踪 ID（用于日志串联）</li>
 * </ul>
 * </p>
 *
 * <p>使用场景：
 * <ul>
 *   <li>业务处理时获取 messageId 进行日志记录</li>
 *   <li>根据 reconsumeTimes 决定是否告警</li>
 *   <li>通过 traceId 串联分布式链路日志</li>
 *   <li>通过 businessKey 进行业务关联查询</li>
 * </ul>
 * </p>
 */
@Data
@Builder
public class MessageContext {
    /** Broker 分配的消息 ID */
    private String msgId;
    /** 业务消息 ID */
    private String messageId;
    /** 业务键 */
    private String businessKey;
    /** 消息 Topic */
    private String topic;
    /** 消息 Tag */
    private String tag;
    /** 当前重试次数（0 表示首次消费） */
    private int reconsumeTimes;
    /** 消息创建时间戳（毫秒） */
    private long bornTimestamp;
    /** 消息存储时间戳（毫秒） */
    private long storeTimestamp;
    /** 消息队列 ID */
    private int queueId;
    /** 消息在队列中的偏移量 */
    private long queueOffset;
    /** 扩展属性 */
    private Map<String, String> properties;
    /** 分布式链路追踪 ID */
    private String traceId;
}
