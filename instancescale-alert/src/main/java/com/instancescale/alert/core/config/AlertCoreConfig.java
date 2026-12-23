package com.instancescale.alert.core.config;

import com.instancescale.alert.core.feishu.FeishuDeliveryMode;
import com.instancescale.alert.core.notify.AlertNotifyChannel;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 告警核心配置模型。
 * <p>
 * 封装告警模块的完整配置，包括通知通道、飞书配置、邮件配置、去重配置和路由规则。
 * 由 {@link com.instancescale.alert.config.AlertCoreConfigFactory} 从 {@link com.instancescale.alert.config.AlertProperties} 构建。
 * </p>
 *
 * @author InstanceScale
 */
@Data
public class AlertCoreConfig {

    /** 是否启用告警模块 */
    private boolean enabled = true;
    /** 通知通道（FEISHU/EMAIL） */
    private AlertNotifyChannel channel = AlertNotifyChannel.FEISHU;
    /** 飞书配置 */
    private FeishuConfig feishu = new FeishuConfig();
    /** 邮件配置 */
    private MailConfig mail = new MailConfig();
    /** 去重配置 */
    private DedupConfig dedup = new DedupConfig();
    /** 路由规则列表 */
    private List<RoutingRule> routingRules = new ArrayList<>();

    /**
     * 飞书配置。
     */
    @Data
    public static class FeishuConfig {
        /** 投递模式（APP/WEBHOOK） */
        private FeishuDeliveryMode mode = FeishuDeliveryMode.APP;
        /** 飞书应用配置（APP 模式使用） */
        private FeishuAppConfig app = new FeishuAppConfig();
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
    public static class FeishuAppConfig {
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
    public static class MailConfig {
        /** 发件人地址 */
        private String from;
        /** 默认收件人 */
        private String defaultTo;
        /** 邮件主题前缀 */
        private String subjectPrefix = "[InstanceScale告警]";
        /** SMTP 主机 */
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
    public static class DedupConfig {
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
        /** 邮件接收人，多个用逗号分隔 */
        private String to;
    }
}
