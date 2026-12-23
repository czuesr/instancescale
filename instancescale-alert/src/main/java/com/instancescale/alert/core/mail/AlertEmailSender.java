package com.instancescale.alert.core.mail;

import com.instancescale.alert.core.config.AlertCoreConfig;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * 告警邮件发送器。
 * <p>
 * 基于 Spring 的 {@link JavaMailSender} 发送 HTML + 纯文本双格式的告警邮件，
 * 支持多个收件人（逗号/分号分隔）。
 * </p>
 *
 * @author InstanceScale
 */
public class AlertEmailSender {

    /** Spring 邮件发送器 */
    private final JavaMailSender mailSender;
    /** 邮件配置 */
    private final AlertCoreConfig.MailConfig mailConfig;

    /**
     * 构造函数。
     *
     * @param mailSender Spring 邮件发送器
     * @param mailConfig 邮件配置
     */
    public AlertEmailSender(JavaMailSender mailSender, AlertCoreConfig.MailConfig mailConfig) {
        this.mailSender = mailSender;
        this.mailConfig = mailConfig;
    }

    /**
     * 发送告警邮件。
     *
     * @param to      收件人，多个用逗号或分号分隔
     * @param content 邮件内容（包含主题、HTML 正文和纯文本正文）
     * @throws IllegalStateException 当收件人或发件人未配置，或发送失败时抛出
     */
    public void send(String to, AlertEmailContent content) {
        if (to == null || to.isBlank()) {
            throw new IllegalStateException("Alert email recipient (to) is not configured");
        }
        if (mailConfig.getFrom() == null || mailConfig.getFrom().isBlank()) {
            throw new IllegalStateException("instancescale.alert.mail.from is not configured");
        }
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(mailConfig.getFrom());
            helper.setTo(parseRecipients(to));
            helper.setSubject(content.subject());
            helper.setText(content.textBody(), content.htmlBody());
            mailSender.send(message);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to send alert email", ex);
        }
    }

    private static String[] parseRecipients(String to) {
        return Arrays.stream(to.split("[,;]"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toArray(String[]::new);
    }
}
