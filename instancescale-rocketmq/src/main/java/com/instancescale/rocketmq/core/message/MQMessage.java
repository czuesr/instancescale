package com.instancescale.rocketmq.core.message;

import com.instancescale.common.context.AdminContext;
import com.instancescale.common.context.UserContext;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * MQ 统一消息体
 * <p>
 * 封装所有 MQ 消息的通用结构，包括消息 ID、业务键、消息体、时间戳、
 * 线程上下文（UserContext/AdminContext）和扩展属性。
 * </p>
 *
 * <p>核心字段说明：
 * <ul>
 *   <li>messageId - 全局唯一消息 ID（UUID，用于幂等和链路追踪）</li>
 *   <li>businessKey - 业务键（用于消息去重和事务回查）</li>
 *   <li>body - 消息体（泛型，支持任意业务对象）</li>
 *   <li>createTime - 消息创建时间</li>
 *   <li>source - 消息来源标识</li>
 *   <li>traceId - 分布式链路追踪 ID</li>
 *   <li>userContext - 用户上下文（自动从线程上下文快照）</li>
 *   <li>adminContext - 管理员上下文（自动从线程上下文快照）</li>
 *   <li>properties - 扩展属性（自定义 KV 对）</li>
 *   <li>headers - 消息头（用于 RocketMQ 消息头传递）</li>
 * </ul>
 * </p>
 *
 * <p>线程上下文传递：
 * 通过 {@link MQMessageThreadContextFiller#fillIfAbsent} 在发送时自动快照当前线程的
 * UserContext 和 AdminContext，消费时可从消息中恢复，实现跨服务的上下文传播。
 * </p>
 *
 * @param <T> 消息体类型
 */
/**
 * MQ 统一消息体
 * <p>
 * 封装所有 MQ 消息的通用结构，包括消息 ID、业务键、消息体、时间戳、
 * 线程上下文（UserContext/AdminContext）和扩展属性。
 * 该类是整个 MQ 框架的核心数据结构，贯穿生产者→Broker→消费者的完整链路。
 * </p>
 *
 * <p>核心字段说明：
 * <ul>
 *   <li>messageId - 全局唯一消息 ID（UUID，用于幂等和链路追踪）</li>
 *   <li>businessKey - 业务键（用于消息去重和事务回查）</li>
 *   <li>body - 消息体（泛型，支持任意业务对象，序列化为 JSON 存储）</li>
 *   <li>createTime - 消息创建时间（使用 OffsetDateTime 支持时区安全）</li>
 *   <li>source - 消息来源标识（如服务名、模块名，便于排查问题）</li>
 *   <li>traceId - 分布式链路追踪 ID（与 MDC 中的 traceId 一致）</li>
 *   <li>userContext - 用户上下文（发送时自动快照，实现跨服务用户传播）</li>
 *   <li>adminContext - 管理员上下文（发送时自动快照，实现跨服务管理员传播）</li>
 *   <li>properties - 扩展属性（自定义 KV 对，用于业务层附加元数据）</li>
 *   <li>headers - RocketMQ 消息头（用于传递 KEYS、messageId 等 Broker 级属性）</li>
 * </ul>
 * </p>
 *
 * <p>线程上下文传递机制：
 * 通过 {@link MQMessageThreadContextFiller#fillIfAbsent} 在发送时自动快照当前线程的
 * UserContext 和 AdminContext，消费时可从消息中恢复，实现跨服务的上下文传播。
 * 传播链路：服务A(线程上下文) -> MQMessage(快照) -> RocketMQ -> 服务B(从MQMessage恢复)
 * </p>
 *
 * <p>序列化说明：
 * 生产者通过 Jackson ObjectMapper 将整个 MQMessage 序列化为 JSON 字符串，
 * 作为 RocketMQ 消息体传输。消费者通过泛型安全的反序列化还原消息。
 * 注意：body 字段的类型信息通过子类泛型参数保留，避免类型擦除问题。
 * </p>
 *
 * @param <T> 消息体类型
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MQMessage<T> implements Serializable {

    /** 序列化版本号，用于 Java 序列化兼容性检查 */
    private static final long serialVersionUID = 1L;

    /** 全局唯一消息 ID（UUID 格式，无连字符，32 位字符串） */
    private String messageId;
    /** 业务键（用于幂等去重、事务回查、消息路由等业务场景） */
    private String businessKey;
    /** 消息体（泛型，支持任意业务对象，序列化时通过 Jackson 多态处理） */
    private T body;
    /** 消息创建时间（使用 OffsetDateTime 支持时区安全，序列化为 ISO-8601 格式） */
    private OffsetDateTime createTime;
    /** 消息来源标识（如服务名、模块名，便于问题排查和链路追踪） */
    private String source;
    /** 分布式链路追踪 ID（与 MDC 中的 traceId 一致，用于日志串联） */
    private String traceId;
    /** 用户上下文（发送时自动从 ThreadLocal 快照，包含 userId、tokenId 等） */
    private UserContext userContext;
    /** 管理员上下文（发送时自动从 ThreadLocal 快照，包含 employeeNumber 等） */
    private AdminContext adminContext;
    /** 扩展属性（自定义 KV 对，用于业务层附加元数据，如业务类型、优先级等） */
    private Map<String, String> properties;

    /** RocketMQ 消息头（用于传递 KEYS、messageId 等 Broker 级属性） */
    @Builder.Default
    private Map<String, String> headers = new HashMap<>();

    /**
     * 快捷创建方法（自动分配 messageId 和 createTime）
     *
     * @param body 消息体
     * @param <T>  消息体类型
     * @return 新的 MQMessage 实例
     */
    public static <T> MQMessage<T> of(T body) {
        return of(body, null);
    }

    /**
     * 快捷创建方法（带 businessKey）
     * <p>自动填充 messageId、createTime，并快照当前线程上下文。</p>
     *
     * @param body        消息体
     * @param businessKey 业务键
     * @param <T>         消息体类型
     * @return 新的 MQMessage 实例
     */
    /**
     * 快捷创建方法（带 businessKey）
     * <p>自动填充 messageId（UUID 无连字符）、createTime（当前时间），
     * 并通过 {@link MQMessageThreadContextFiller#fillIfAbsent} 快照当前线程上下文。</p>
     *
     * <p>此方法是业务方创建消息的主要入口，确保每条消息都携带完整的元数据。</p>
     *
     * @param body        消息体
     * @param businessKey 业务键（用于幂等和回查，可为 null）
     * @param <T>         消息体类型
     * @return 新的 MQMessage 实例（已填充线程上下文）
     */
    public static <T> MQMessage<T> of(T body, String businessKey) {
        MQMessage<T> message = MQMessage.<T>builder()
                .messageId(UUID.randomUUID().toString().replace("-", ""))
                .businessKey(businessKey)
                .body(body)
                .createTime(OffsetDateTime.now(java.time.ZoneOffset.UTC))
                .properties(new HashMap<>())
                .build();
        // 自动快照当前线程的 UserContext 和 AdminContext，实现跨服务上下文传播
        MQMessageThreadContextFiller.fillIfAbsent(message);
        return message;
    }

    /**
     * 添加扩展属性
     *
     * @param key   属性键
     * @param value 属性值
     * @return 当前实例（链式调用）
     */
    public MQMessage<T> addProperty(String key, String value) {
        if (this.properties == null) {
            this.properties = new HashMap<>();
        }
        this.properties.put(key, value);
        return this;
    }

    /**
     * 获取扩展属性
     *
     * @param key 属性键
     * @return 属性值，不存在返回 null
     */
    public String getProperty(String key) {
        return this.properties == null ? null : this.properties.get(key);
    }
}
