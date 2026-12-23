package com.instancescale.alert.core.routing;

import com.instancescale.alert.core.config.AlertCoreConfig;
import com.instancescale.alert.core.dedup.AlertDedupService;
import com.instancescale.alert.core.feishu.FeishuAppMessageSender;
import com.instancescale.alert.core.feishu.FeishuDeliveryMode;
import com.instancescale.alert.core.feishu.FeishuMessageFormatter;
import com.instancescale.alert.core.feishu.FeishuWebhookSender;
import com.instancescale.alert.core.mail.AlertEmailFormatter;
import com.instancescale.alert.core.mail.AlertEmailSender;
import com.instancescale.alert.core.model.AlertEvent;
import com.instancescale.alert.core.model.AlertSource;
import com.instancescale.alert.core.notify.AlertNotifyChannel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 告警分发器。
 * <p>
 * 核心调度组件：接收告警事件列表，执行去重、路由、格式化和发送全流程。
 * 支持飞书（APP/WEBHOOK）和邮件两种通知通道。
 * </p>
 * <p>
 * 分发流程：
 * <ol>
 *   <li>去重检查（{@link AlertDedupService}）</li>
 *   <li>路由解析（{@link AlertRoutingService}/{@link EmailRoutingService}）</li>
 *   <li>按投递目标分组</li>
 *   <li>格式化消息并发送</li>
 * </ol>
 * </p>
 *
 * @author InstanceScale
 */
public class AlertDispatcher {

    /** 告警核心配置 */
    private final AlertCoreConfig config;
    /** 通知通道 */
    private final AlertNotifyChannel channel;
    /** 飞书投递模式 */
    private final FeishuDeliveryMode feishuMode;
    /** 飞书 Webhook 发送器 */
    private final FeishuWebhookSender webhookSender;
    /** 飞书 APP 发送器 */
    private final FeishuAppMessageSender appSender;
    /** 邮件发送器 */
    private final AlertEmailSender emailSender;
    /** 飞书路由服务 */
    private final AlertRoutingService feishuRoutingService;
    /** 邮件路由服务 */
    private final EmailRoutingService emailRoutingService;
    /** 去重服务 */
    private final AlertDedupService dedupService;

    /**
     * 构造函数。
     *
     * @param config    告警核心配置
     * @param appSender 飞书 APP 发送器（可为 null，APP 模式必须提供）
     * @param emailSender 邮件发送器（可为 null，EMAIL 模式必须提供）
     */
    public AlertDispatcher(AlertCoreConfig config,
                           FeishuAppMessageSender appSender,
                           AlertEmailSender emailSender) {
        this.config = config;
        this.channel = config.getChannel();
        this.feishuMode = config.getFeishu().getMode();
        this.webhookSender = new FeishuWebhookSender();
        this.appSender = appSender;
        this.emailSender = emailSender;
        this.feishuRoutingService = new AlertRoutingService(config);
        this.emailRoutingService = new EmailRoutingService(config);
        this.dedupService = new AlertDedupService(config.getDedup());
    }

    /**
     * 分发告警事件列表。
     *
     * @param events 告警事件列表
     * @return 分发结果，包含接收数、发送数和跳过数
     */
    public DispatchResult dispatch(List<AlertEvent> events) {
        if (!config.isEnabled() || events == null || events.isEmpty()) {
            return DispatchResult.empty();
        }
        if (channel == AlertNotifyChannel.EMAIL) {
            if (emailSender == null) {
                throw new IllegalStateException("instancescale.alert.channel=email requires AlertEmailSender bean");
            }
            return dispatchEmail(events);
        }
        if (feishuMode == FeishuDeliveryMode.APP && appSender == null) {
            throw new IllegalStateException("instancescale.alert.feishu.mode=app requires FeishuAppMessageSender bean");
        }
        return dispatchFeishu(events);
    }

    private DispatchResult dispatchEmail(List<AlertEvent> events) {
        dedupService.cleanup();
        Map<String, List<AlertEvent>> byTarget = new LinkedHashMap<>();
        int skipped = 0;
        for (AlertEvent event : events) {
            if (dedupService.shouldSkip(event)) {
                skipped++;
                continue;
            }
            EmailDeliveryTarget target = emailRoutingService.resolve(event.getApplication());
            if (!target.isConfigured()) {
                skipped++;
                continue;
            }
            byTarget.computeIfAbsent(target.dedupKey(), k -> new ArrayList<>()).add(event);
        }

        int sent = 0;
        String subjectPrefix = config.getMail().getSubjectPrefix();
        for (Map.Entry<String, List<AlertEvent>> entry : byTarget.entrySet()) {
            List<AlertEvent> batch = entry.getValue();
            if (batch.isEmpty()) {
                continue;
            }
            EmailDeliveryTarget target = emailRoutingService.resolve(batch.get(0).getApplication());
            AlertSource source = batch.get(0).getSource();
            var content = AlertEmailFormatter.formatBatch(source.name(), batch, subjectPrefix);
            emailSender.send(target.to(), content);
            sent++;
        }
        return new DispatchResult(events.size(), sent, skipped);
    }

    private DispatchResult dispatchFeishu(List<AlertEvent> events) {
        dedupService.cleanup();
        Map<String, List<AlertEvent>> byTarget = new LinkedHashMap<>();
        int skipped = 0;
        for (AlertEvent event : events) {
            if (dedupService.shouldSkip(event)) {
                skipped++;
                continue;
            }
            FeishuDeliveryTarget target = feishuRoutingService.resolve(event.getApplication());
            if (!target.isConfigured()) {
                skipped++;
                continue;
            }
            byTarget.computeIfAbsent(target.dedupKey(), k -> new ArrayList<>()).add(event);
        }

        int sent = 0;
        for (Map.Entry<String, List<AlertEvent>> entry : byTarget.entrySet()) {
            List<AlertEvent> batch = entry.getValue();
            if (batch.isEmpty()) {
                continue;
            }
            FeishuDeliveryTarget target = feishuRoutingService.resolve(batch.get(0).getApplication());
            AlertSource source = batch.get(0).getSource();
            String text = FeishuMessageFormatter.formatBatch(source.name(), batch);
            sendFeishu(target, text);
            sent++;
        }
        return new DispatchResult(events.size(), sent, skipped);
    }

    private void sendFeishu(FeishuDeliveryTarget target, String text) {
        if (target.mode() == FeishuDeliveryMode.WEBHOOK) {
            webhookSender.sendText(target.webhookUrl(), target.webhookSecret(), text);
            return;
        }
        appSender.sendText(target.receiveId(), target.receiveIdType(), text);
    }

    /**
     * 分发单条告警事件。
     *
     * @param event 告警事件
     */
    public void dispatchSingle(AlertEvent event) {
        dispatch(List.of(event));
    }

    /**
     * 分发结果记录。
     *
     * @param received 接收的告警总数
     * @param sent     成功发送的通知数
     * @param skipped  被去重或配置缺失跳过的告警数
     */
    public record DispatchResult(int received, int sent, int skipped) {

        /**
         * 创建空结果。
         *
         * @return 空的分发结果
         */
        static DispatchResult empty() {
            return new DispatchResult(0, 0, 0);
        }
    }
}
