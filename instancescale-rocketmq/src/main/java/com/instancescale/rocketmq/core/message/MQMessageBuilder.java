package com.instancescale.rocketmq.core.message;

import com.instancescale.common.context.AdminContext;
import com.instancescale.common.context.UserContext;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * MQ 消息构建器
 * <p>
 * 提供流式 API 构建 MQMessage 对象，支持设置消息 ID、业务键、消息体、
 * 时间戳、线程上下文和扩展属性等所有字段。
 * </p>
 *
 * <p>与 {@link MQMessage#of} 的区别：
 * <ul>
 *   <li>MQMessage.of() - 快捷方法，自动生成 messageId 和 createTime</li>
 *   <li>MQMessageBuilder - 完全控制所有字段，支持自定义 messageId、source、traceId 等</li>
 * </ul>
 * </p>
 *
 * <p>使用示例：
 * <pre>
 * MQMessage&lt;OrderDTO&gt; message = MQMessageBuilder.&lt;OrderDTO&gt;create(orderDTO)
 *     .businessKey("ORDER_12345")
 *     .source("order-service")
 *     .traceId(MDC.get("traceId"))
 *     .property("priority", "HIGH")
 *     .build();
 * </pre>
 * </p>
 *
 * <p>构建流程：
 * <ol>
 *   <li>create() - 创建 Builder 实例，自动生成 messageId 和 createTime</li>
 *   <li>链式设置各字段（businessKey、body、source 等）</li>
 *   <li>build() - 构建 MQMessage，并自动调用 fillIfAbsent 填充线程上下文</li>
 * </ol>
 * </p>
 *
 * @param <T> 消息体类型
 */
public class MQMessageBuilder<T> {
    /** 消息 ID（默认自动生成 UUID，可通过 messageId() 方法覆盖） */
    private String messageId;
    /** 业务键（用于幂等去重和事务回查） */
    private String businessKey;
    /** 消息体（泛型，支持任意业务对象） */
    private T body;
    /** 消息创建时间（默认当前时间，可通过 createTime() 方法覆盖） */
    private OffsetDateTime createTime;
    /** 消息来源标识（如服务名、模块名） */
    private String source;
    /** 分布式链路追踪 ID */
    private String traceId;
    /** 用户上下文（发送时自动快照） */
    private UserContext userContext;
    /** 管理员上下文（发送时自动快照） */
    private AdminContext adminContext;
    /** 扩展属性（自定义 KV 对） */
    private Map<String, String> properties;

    private MQMessageBuilder() {
        this.messageId = UUID.randomUUID().toString().replace("-", "");
        this.createTime = OffsetDateTime.now(java.time.ZoneOffset.UTC);
        this.properties = new HashMap<>();
    }

    public static <T> MQMessageBuilder<T> create() {
        return new MQMessageBuilder<>();
    }

    public static <T> MQMessageBuilder<T> create(T body) {
        MQMessageBuilder<T> builder = new MQMessageBuilder<>();
        builder.body = body;
        return builder;
    }

    public MQMessageBuilder<T> messageId(String messageId) {
        this.messageId = messageId;
        return this;
    }

    public MQMessageBuilder<T> businessKey(String businessKey) {
        this.businessKey = businessKey;
        return this;
    }

    public MQMessageBuilder<T> body(T body) {
        this.body = body;
        return this;
    }

    public MQMessageBuilder<T> createTime(OffsetDateTime createTime) {
        this.createTime = createTime;
        return this;
    }

    public MQMessageBuilder<T> source(String source) {
        this.source = source;
        return this;
    }

    public MQMessageBuilder<T> traceId(String traceId) {
        this.traceId = traceId;
        return this;
    }

    public MQMessageBuilder<T> userContext(UserContext userContext) {
        this.userContext = userContext;
        return this;
    }

    public MQMessageBuilder<T> adminContext(AdminContext adminContext) {
        this.adminContext = adminContext;
        return this;
    }

    public MQMessageBuilder<T> property(String key, String value) {
        this.properties.put(key, value);
        return this;
    }

    public MQMessageBuilder<T> properties(Map<String, String> properties) {
        if (properties != null) {
            this.properties.putAll(properties);
        }
        return this;
    }

    /**
     * 构建 MQMessage 实例
     * <p>构建完成后自动调用 {@link MQMessageThreadContextFiller#fillIfAbsent} 填充线程上下文。</p>
     *
     * @return 完整的 MQMessage 实例
     */
    public MQMessage<T> build() {
        MQMessage<T> message = MQMessage.<T>builder().messageId(messageId)
                .businessKey(businessKey).body(body).createTime(createTime)
                .source(source).traceId(traceId).userContext(userContext)
                .adminContext(adminContext).properties(properties).build();
        MQMessageThreadContextFiller.fillIfAbsent(message);
        return message;
    }
}