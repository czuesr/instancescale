package com.instancescale.alert.core.mail;

/**
 * 告警邮件内容数据类。
 *
 * @param subject  邮件主题
 * @param htmlBody HTML 格式正文
 * @param textBody 纯文本格式正文
 * @author InstanceScale
 */
public record AlertEmailContent(String subject, String htmlBody, String textBody) {
}
