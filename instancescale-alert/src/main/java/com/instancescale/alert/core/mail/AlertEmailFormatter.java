package com.instancescale.alert.core.mail;

import com.instancescale.alert.core.model.AlertEvent;
import com.instancescale.alert.core.model.AlertStatus;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 告警邮件内容格式化器。
 * <p>
 * 将 {@link AlertEvent} 列表格式化为 HTML + 纯文本双格式的邮件内容，
 * 支持单条和批量告警两种模式。
 * </p>
 *
 * @author InstanceScale
 */
public final class AlertEmailFormatter {

    /** 日期时间格式化器 */
    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.of("UTC"));

    /** 私有构造函数，防止工具类被实例化 */
    private AlertEmailFormatter() {
    }

    public static AlertEmailContent formatBatch(String source, List<AlertEvent> events, String subjectPrefix) {
        String prefix = subjectPrefix == null || subjectPrefix.isBlank() ? "[InstanceScale告警]" : subjectPrefix.trim();
        if (events.size() == 1) {
            AlertEvent e = events.get(0);
            String status = e.getStatus() == AlertStatus.RESOLVED ? "已恢复" : "触发中";
            String subject = prefix + " " + status + " | " + nullToDash(e.getAlertName()) + " | " + nullToDash(e.getApplication());
            return new AlertEmailContent(subject, buildHtml(source, events), buildText(source, events));
        }
        String subject = prefix + " 批量告警(" + events.size() + "条) | " + source;
        return new AlertEmailContent(subject, buildHtml(source, events), buildText(source, events));
    }

    private static String buildText(String source, List<AlertEvent> events) {
        StringBuilder sb = new StringBuilder();
        sb.append("InstanceScale监控告警\n");
        sb.append("来源: ").append(source).append("\n");
        sb.append("条数: ").append(events.size()).append("\n");
        sb.append("时间: ").append(TIME_FMT.format(Instant.now())).append("\n");
        sb.append("------------------------------------------\n");

        int limit = Math.min(events.size(), 10);
        for (int i = 0; i < limit; i++) {
            sb.append(formatEventText(events.get(i))).append("\n------------------------------------------\n");
        }

        if (events.size() > limit) {
            sb.append("... 另有 ").append(events.size() - limit).append(" 条未展示\n");
        }

        return sb.toString().trim();
    }

    private static String formatEventText(AlertEvent event) {
        StringBuilder sb = new StringBuilder();
        sb.append("告警名: ").append(nullToDash(event.getAlertName())).append("\n");
        sb.append("标题: ").append(nullToDash(event.getTitle())).append("\n");
        sb.append("应用: ").append(nullToDash(event.getApplication())).append("\n");
        sb.append("级别: ").append(event.getSeverity()).append("\n");
        sb.append("状态: ").append(event.getStatus()).append("\n");

        if (event.getFiredAt() != null) {
            sb.append("触发时间: ").append(TIME_FMT.format(event.getFiredAt())).append("\n");
        }

        if (event.getDetail() != null && !event.getDetail().isBlank()) {
            sb.append("详情: ").append(event.getDetail()).append("\n");
        }

        appendLabelsText(sb, event.getLabels());
        return sb.toString().trim();
    }

    private static String buildHtml(String source, List<AlertEvent> events) {
        StringBuilder rows = new StringBuilder();
        int limit = Math.min(events.size(), 10);
        for (int i = 0; i < limit; i++) {
            rows.append(eventRow(events.get(i)));
        }

        String more = events.size() > limit
                ? "<p style=\"color:#666\">另有 " + (events.size() - limit) + " 条未展示</p>"
                : "";

        return """
                <!DOCTYPE html>
                <html><head><meta charset="UTF-8"></head>
                <body style="font-family:Segoe UI,Arial,sans-serif;background:#f5f6f8;padding:16px">
                <div style="max-width:720px;margin:0 auto;background:#fff;border-radius:8px;padding:20px;border:1px solid #e5e6eb">
                    <h2 style="margin:0 0 8px;color:#1f2329">InstanceScale 监控告警</h2>
                    <p style="margin:0 0 16px;color:#646a73">来源: <b>%s</b> &nbsp;|&nbsp; 条数: <b>%d</b> &nbsp;|&nbsp; 通知时间: %s</p>
                    <table style="width:100%%;border-collapse:collapse;font-size:14px">
                        <thead>
                            <tr style="background:#f2f3f5;text-align:left">
                                <th style="padding:8px;border:1px solid #e5e6eb">状态</th>
                                <th style="padding:8px;border:1px solid #e5e6eb">告警名</th>
                                <th style="padding:8px;border:1px solid #e5e6eb">应用</th>
                                <th style="padding:8px;border:1px solid #e5e6eb">级别</th>
                                <th style="padding:8px;border:1px solid #e5e6eb">时间</th>
                                <th style="padding:8px;border:1px solid #e5e6eb">详情</th>
                            </tr>
                        </thead>
                        <tbody>%s</tbody>
                    </table>
                    %s
                    <p style="margin-top:16px;font-size:12px;color:#8f959e">本邮件由 instancescale-alert 自动发送，请勿直接回复。</p>
                </div>
                </body></html>
                """.formatted(escapeHtml(source), events.size(), TIME_FMT.format(Instant.now()), rows, more);
    }

    private static String eventRow(AlertEvent event) {
        String statusColor = event.getStatus() == AlertStatus.RESOLVED ? "#00b42a" : "#f53f3f";
        String statusText = event.getStatus() == AlertStatus.RESOLVED ? "已恢复" : "触发中";
        String time = event.getFiredAt() != null ? TIME_FMT.format(event.getFiredAt()) : "-";
        String detail = event.getDetail() != null
                ? escapeHtml(event.getDetail())
                : escapeHtml(nullToDash(event.getTitle()));

        return """
                <tr>
                    <td style="padding:8px;border:1px solid #e5e6eb;color:%s"><b>%s</b></td>
                    <td style="padding:8px;border:1px solid #e5e6eb">%s</td>
                    <td style="padding:8px;border:1px solid #e5e6eb">%s</td>
                    <td style="padding:8px;border:1px solid #e5e6eb">%s</td>
                    <td style="padding:8px;border:1px solid #e5e6eb">%s</td>
                    <td style="padding:8px;border:1px solid #e5e6eb">%s</td>
                </tr>
                """.formatted(
                statusColor,
                statusText,
                escapeHtml(nullToDash(event.getAlertName())),
                escapeHtml(nullToDash(event.getApplication())),
                escapeHtml(String.valueOf(event.getSeverity())),
                escapeHtml(time),
                detail);
    }

    private static void appendLabelsText(StringBuilder sb, Map<String, String> labels) {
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

    private static String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
