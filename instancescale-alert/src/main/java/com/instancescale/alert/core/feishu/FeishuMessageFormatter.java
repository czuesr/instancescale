package com.instancescale.alert.core.feishu;

import com.instancescale.alert.core.model.AlertEvent;
import com.instancescale.alert.core.model.AlertStatus;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 飞书消息格式化器。
 * <p>
 * 将 {@link AlertEvent} 格式化为飞书文本消息，
 * 支持单条和批量告警两种模式。
 * </p>
 *
 * @author InstanceScale
 */
public final class FeishuMessageFormatter {

    /** 日期时间格式化器 */
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.of("UTC"));

    /** 私有构造函数，防止工具类被实例化 */
    private FeishuMessageFormatter() {
    }

    /**
     * 格式化单条告警为飞书文本消息。
     *
     * @param event 告警事件
     * @return 格式化后的文本消息
     */
    public static String formatSingle(AlertEvent event) {
        String statusEmoji = event.getStatus() == AlertStatus.RESOLVED ? "🟢" : "🚨";
        StringBuilder sb = new StringBuilder();

        sb.append(statusEmoji).append(" [").append(event.getSource()).append("] ");
        sb.append(event.getTitle() != null ? event.getTitle() : event.getAlertName()).append("\n");
        sb.append("应用: ").append(nullToDash(event.getApplication())).append("\n");
        sb.append("级别: ").append(event.getSeverity()).append("\n");
        sb.append("状态: ").append(event.getStatus()).append("\n");

        if (event.getFiredAt() != null) {
            sb.append("时间: ").append(TIME_FMT.format(event.getFiredAt())).append("\n");
        }

        if (event.getDetail() != null && !event.getDetail().isBlank()) {
            sb.append("详情: ").append(event.getDetail()).append("\n");
        }

        appendLabels(sb, event.getLabels());
        return sb.toString().trim();
    }

    /**
     * 格式化批量告警为飞书文本消息。
     * <p>
     * 单条时调用 {@link #formatSingle}，多条时使用分隔线分隔，最多展示 10 条。
     * </p>
     *
     * @param source 告警来源名称
     * @param events 告警事件列表
     * @return 格式化后的文本消息
     */
    public static String formatBatch(String source, List<AlertEvent> events) {
        if (events.size() == 1) {
            return formatSingle(events.get(0));
        }
        StringBuilder sb = new StringBuilder();
        sb.append("🚨 [").append(source).append("] 批量告警 (").append(events.size()).append(" 条)\n");
        int limit = Math.min(events.size(), 10);
        for (int i = 0; i < limit; i++) {
            AlertEvent e = events.get(i);
            sb.append("---\n").append(formatSingle(e)).append("\n");
        }
        if (events.size() > limit) {
            sb.append("... 另有 ").append(events.size() - limit).append(" 条未展示");
        }
        return sb.toString().trim();
    }

    private static void appendLabels(StringBuilder sb, Map<String, String> labels) {
        if (labels == null || labels.isEmpty()) {
            return;
        }
        String line = labels.entrySet().stream()
                .map(e -> e.getKey() + "=" + e.getValue())
                .collect(Collectors.joining(", "));
        sb.append("标签: ").append(line).append("\n");
    }

    private static String nullToDash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }
}
