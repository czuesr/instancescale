package com.instancescale.userlog.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 用户操作日志配置属性类
 * ============================================================
 * 绑定 application.yml 中 instancescale.userlog.* 前缀的配置项。
 *
 * 配置示例：
 * instancescale:
 *   userlog:
 *     enabled: true
 *     service-name: my-service
 *     max-params-length: 2048
 *     mq:
 *       type: rocketmq
 *       topic: user-action-log-topic
 *       consumer-group: user-action-log
 *
 * 核心配置项说明：
 * - enabled: 模块总开关，false 时整个模块不装配
 * - serviceName: 日志中标识来源服务，默认取 spring.application.name
 * - maxParamsLength: 请求参数 JSON 序列化后的最大长度，超出部分截断
 * - mq: MQ 投递相关配置（topic、tag、消费者组等）
 *
 * @author instancescale
 */
@Data
@ConfigurationProperties(prefix = "instancescale.userlog")
public class UserLogProperties {
    /** 模块总开关，false 时不加载任何日志相关 Bean */
    private boolean enabled = true;

    /** 来源服务名称，用于日志标识，为空时自动取 spring.application.name */
    private String serviceName;

    /** 请求参数 JSON 序列化后的最大字符数，超出部分会被截断 */
    private int maxParamsLength = 2048;

    /**
     * 是否信任 {@code X-Forwarded-For} 等代理头。默认 false，避免客户端伪造审计 IP。
     * 仅在服务位于可信反向代理之后时打开。
     */
    private boolean trustForwardedHeaders = false;

    /** MQ 投递配置 */
    private MqConfig mq = new MqConfig();

    /**
     * MQ 配置子类
     * 包含 RocketMQ/RabbitMQ 等消息队列的 topic、tag、消费者组等配置。
     * 默认配置指向 RocketMQ，若使用 RabbitMQ 需切换 exchange/routingKey。
     */
    @Data
    public static class MqConfig {
        /** MQ 类型，目前支持 rocketmq */
        private String type = "rocketmq";

        /** RocketMQ Topic：用户操作日志消息投递的目标 Topic */
        private String topic = "user-action-log-topic";

        /** RabbitMQ Exchange（备用配置，当前未使用） */
        private String exchange = "user.action.log.exchange";

        /** RabbitMQ RoutingKey（备用配置） */
        private String routingKey = "";

        /** 延迟消息 Exchange（备用配置） */
        private String delayExchange = "";

        /** 消费者组名称：MQ 消费端使用，确保同一消息只被一个实例消费 */
        private String consumerGroup = "user-action-log";

        /** 队列名称（备用配置） */
        private String queue = "user.action.log.queue";
    }
}
