package com.instancescale.rocketmq.config;

import com.alibaba.fastjson2.JSON;
import jakarta.annotation.PostConstruct;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

import lombok.NoArgsConstructor;

/**
 * RocketMQ 配置属性类
 * <p>
 * 映射 instancescale.rocketmq 前缀下的所有配置项，提供类型安全的配置访问。
 * 支持生产者、消费者、幂等、客户端资源、重连、死信告警、重试告警等配置。
 * </p>
 *
 * <p>配置层级：
 * <pre>
 * instancescale.rocketmq:
 *   enabled: true                    # 模块总开关
 *   topic-prefix: ""                 # Topic 前缀（多环境隔离）
 *   producer:
 *     send-timeout: 3000             # 发送超时（ms）
 *     retry-times: 2                 # 发送重试次数
 *   consumer:
 *     consumer-group-suffix: ""      # 消费者组后缀
 *     consume-thread-min: 20         # 消费线程最小数
 *     consume-thread-max: 64         # 消费线程最大数
 *     max-reconsume-times: -1        # 最大重试次数（-1 使用默认值16）
 *   idempotent:
 *     enabled: true                  # 幂等开关
 *     key-prefix: "mq:idempotent:"   # Redis key 前缀
 *     expire-seconds: 86400          # 已消费状态过期时间
 *   client:
 *     enabled: false                 # 客户端资源自定义开关
 * </pre>
 * </p>
 */
@Data
@Slf4j
@NoArgsConstructor
@ConfigurationProperties(prefix = "instancescale.rocketmq")
public class RocketMQProperties {

    /** 模块总开关，false 时禁用所有 MQ 功能 */
    private boolean enabled = true;
    /** Topic 前缀，用于多环境隔离（如 dev-、prod-） */
    private String topicPrefix = "";
    /**
     * 消费者组后缀顶层别名，对应 {@code instancescale.rocketmq.consumer-group-suffix}。
     * 若 {@code consumer.consumer-group-suffix} 未配，绑定后写入 {@link ConsumerConfig}。
     */
    private String consumerGroupSuffix = "";
    /** 死信队列测试模式开关 */
    private boolean dlqTest = false;
    /** 死信队列告警配置 */
    private DlqAlert dlqAlert = new DlqAlert();
    /** 重试告警配置 */
    private RetryAlert retryAlert = new RetryAlert();
    /** 生产者配置 */
    private ProducerConfig producer = new ProducerConfig();
    /** 消费者配置 */
    private ConsumerConfig consumer = new ConsumerConfig();
    /** 幂等配置 */
    private IdempotentConfig idempotent = new IdempotentConfig();
    /** 客户端资源配置 */
    private ClientResourceConfig client = new ClientResourceConfig();
    /** 发送重连配置 */
    private SendReconnectConfig sendReconnect = new SendReconnectConfig();


    // ========== 内部静态配置类 ==========

    /**
     * 生产者配置
     */
    @Data
    public static class ProducerConfig {
        /** 发送超时时间（毫秒），默认 3000ms */
        private int sendTimeout = 3000;
        /** 发送重试次数，默认 2 次 */
        private int retryTimes = 2;
        /** 是否启用发送追踪日志 */
        private boolean enableTrace = false;
    }

    /**
     * 消费者配置
     */
    @Data
    public static class ConsumerConfig {
        /** 消费者组后缀，用于区分同一消费者在不同环境的组名 */
        private String consumerGroupSuffix = "";
        /** 消费线程池最小线程数，默认 20 */
        private int consumeThreadMin = 20;
        /** 消费线程池最大线程数，默认 64 */
        private int consumeThreadMax = 64;
        /** 最大重试次数，-1 使用 RocketMQ 默认值（16次） */
        private int maxReconsumeTimes = -1;
        /** 顺序消费失败时暂停时间（毫秒），避免频繁重试 */
        private long suspendTimeMillis = 1000;
        /** 重试耗尽后是否主动发送至 DLQ（默认由 RocketMQ 自动处理） */
        private boolean dlqOneExhausted = false;
    }

    /**
     * 幂等配置
     */
    @Data
    public static class IdempotentConfig {
        /** 幂等开关 */
        private boolean enabled = true;
        /** Redis key 前缀，避免与其他业务冲突 */
        private String keyPrefix = "mq:idempotent:";
        /** 已消费状态过期时间（秒），默认 24 小时 */
        private long expireSeconds = 86400;
        /** 消费中状态过期时间（秒），默认 5 分钟，防止死锁 */
        private long consumingExpireSeconds = 300;
    }

    /**
     * 客户端资源配置
     * <p>允许自定义 RocketMQ 底层客户端参数，如线程数、心跳间隔等。</p>
     */
    @Data
    public static class ClientResourceConfig {
        /** 是否启用客户端资源自定义 */
        private boolean enabled = false;
        /** 实例名称（同一 JVM 内需唯一） */
        private String instanceName;
        /** 回调线程数（影响异步发送性能） */
        private Integer clientCallbackExecutorThreads;
        /** NameServer 轮询间隔（毫秒） */
        private Integer pollNameServerIntervalMs;
        /** Broker 心跳间隔（毫秒） */
        private Integer heartbeatBrokerIntervalMs;
        /** 是否启用异步背压（防止异步发送积压） */
        private Boolean asyncBackpressureEnabled;
        /** 异步背压最大在途消息数 */
        private Integer asyncBackpressureMaxInFlight;
        /** 是否使用 VIP 通道发送（快速通道） */
        private Boolean sendMessageWithVipChannel;
    }

    /**
     * 发送重连配置
     * <p>
     * 针对瞬态网络异常（如 ConnectException、SocketTimeoutException）的自动重连机制。
     * 使用指数退避策略，避免频繁重试加重服务端压力。
     * </p>
     */
    @Data
    public static class SendReconnectConfig {
        /** 是否启用发送重连 */
        private boolean enabled = false;
        /** 最大重试次数 */
        private int maxAttempts = 3;
        /** 初始退避时间（毫秒） */
        private long initialBackoffMs = 200L;
        /** 最大退避时间（毫秒） */
        private long maxBackoffMs = 5000L;
    }

    /**
     * 死信队列告警配置
     */
    @Data
    public static class DlqAlert {
        /** 是否启用飞书告警 */
        private boolean enabled = false;
        /** 飞书消息模板编码 */
        private String feishuTemplateCode;
        /** 飞书接收类型（4=指定用户） */
        private Byte feishuReceiveType = 4;
        /** 飞书接收者 ID 列表 */
        private List<String> feishuReceiveIds = new ArrayList<>();
    }

    /**
     * 重试告警配置
     */
    @Data
    public static class RetryAlert {
        /** 是否启用重试告警 */
        private boolean enabled = false;
        /** 触发告警的最小重试次数 */
        private int minConsumeTimes = 3;
        /** 告警去重 TTL（秒），默认 48 小时 */
        private long dedupeTtlSeconds = 172800L;
        /** 飞书消息模板编码 */
        private String feishuTemplateCode;
        /** 飞书接收类型 */
        private Byte feishuReceiveType = 4;
        /** 飞书接收者 ID 列表 */
        private List<String> feishuReceiveIds = new ArrayList<>();
    }


    // ========== 业务方法 ==========

    /**
     * 解析 Topic 名称（添加前缀）
     * <p>
     * 根据配置的 topicPrefix 为 Topic 添加环境前缀，实现多环境隔离。
     * 例如：topicPrefix="dev-"，topicName="ORDER_TOPIC" -> "dev-ORDER_TOPIC"
     * </p>
     *
     * <p>使用场景：
     * <ul>
     *   <li>多环境隔离：dev、test、prod 使用不同的 Topic 前缀</li>
     *   <li>灰度发布：灰度环境使用独立的 Topic 前缀</li>
     * </ul>
     * </p>
     *
     * @param topicName 原始 Topic 名称
     * @return 添加前缀后的 Topic 名称
     */
    public String resolveTopic(String topicName) {
        if (!org.springframework.util.StringUtils.hasText(topicName)) {
            return topicName;
        }
        if (!org.springframework.util.StringUtils.hasText(topicPrefix)) {
            return topicName;
        }
        return topicPrefix + topicName;
    }

    /**
     * 应用初始化完成后打印完整配置
     * <p>便于运维排查配置是否正确加载，使用 FastJSON 序列化输出。</p>
     */
    @PostConstruct
    public void applyAliasesAndLog() {
        if (!org.springframework.util.StringUtils.hasText(consumer.getConsumerGroupSuffix())
                && org.springframework.util.StringUtils.hasText(consumerGroupSuffix)) {
            consumer.setConsumerGroupSuffix(consumerGroupSuffix);
        }
    }
}
