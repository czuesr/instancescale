package com.instancescale.alert.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 告警模块配置属性类。
 * <p>
 * 绑定 {@code instancescale.alert.*} 前缀的配置项，
 * 控制告警功能的开关、通知通道、网关端点、飞书/邮件配置等。
 * </p>
 *
 * @author InstanceScale
 */
@Data
@ConfigurationProperties(prefix = "instancescale.alert")
public class AlertProperties {

    /** 是否启用告警模块 */
    private boolean enabled = true;

    /**
     * 通知通道：email（SMTP 邮件）或 feishu（飞书，含 app/webhook 模式）。
     */
    private String channel = "feishu";

    /** 网关配置（Webhook 接收端点） */
    private final Gateway gateway = new Gateway();
    /** 飞书配置 */
    private final Feishu feishu = new Feishu();
    /** 邮件配置 */
    private final Mail mail = new Mail();
    /** 去重配置 */
    private final Dedup dedup = new Dedup();
    /** 路由规则列表 */
    private List<RoutingRule> routing = new ArrayList<>();

    /**
     * 网关配置（Webhook 接收端点）。
     */
    @Data
    public static class Gateway {
        /** 是否启用 Webhook 接收端点 */
        private boolean enabled = false;
        /** Prometheus Alertmanager Webhook 路径 */
        private String prometheusPath = "/instancescale/alert/prometheus";
        /** SkyWalking OAP Webhook 路径 */
        private String skywalkingPath = "/instancescale/alert/skywalking";
    }

    /**
     * 飞书配置。
     */
    @Data
    public static class Feishu {
        /** 投递模式：app（开放平台应用）或 webhook（自定义机器人） */
        private String mode = "app";
        /** 飞书应用配置（APP 模式使用） */
        private final App app = new App();
        /** 默认接收者 ID */
        private String defaultReceiveId;
        /** 接收者 ID 类型，默认 "open_id" */
        private String receiveIdType = "open_id";
        /** 默认 Webhook URL（WEBHOOK 模式使用） */
        private String defaultWebhookUrl;
        /** 签名密钥 */
        private String secret;
    }

    /**
     * 飞书应用配置。
     */
    @Data
    public static class App {
        /** 飞书应用 App ID */
        private String appId;
        /** 飞书应用 App Secret */
        private String appSecret;
        /** 飞书 API 基础 URL */
        private String baseUrl = "https://open.feishu.cn";
    }

    /**
     * 邮件配置。
     */
    @Data
    public static class Mail {
        /** 发件人地址 */
        private String from;
        /** 默认收件人 */
        private String defaultTo;
        /** 邮件主题前缀 */
        private String subjectPrefix = "[InstanceScale告警]";
        /** SMTP 主机（未配置 spring.mail 时使用） */
        private String host;
        /** SMTP 端口 */
        private Integer port = 465;
        /** SMTP 用户名 */
        private String username;
        /** SMTP 密码 */
        private String password;
        /** 是否启用 SSL */
        private boolean ssl = true;
    }

    /**
     * 去重配置。
     */
    @Data
    public static class Dedup {
        /** 是否启用去重 */
        private boolean enabled = true;
        /** 去重窗口大小（秒），默认 5 分钟 */
        private int windowSeconds = 300;
    }

    /**
     * 路由规则定义。
     */
    @Data
    public static class RoutingRule {
        /** 应用名匹配模式（支持 * 通配符） */
        private String application;
        /** 飞书接收者 ID */
        private String receiveId;
        /** 飞书接收者 ID 类型 */
        private String receiveIdType;
        /** 飞书 Webhook URL */
        private String webhookUrl;
        /** 签名密钥 */
        private String secret;
        /** 邮件收件人，多个用逗号分隔 */
        private String to;
    }
}
