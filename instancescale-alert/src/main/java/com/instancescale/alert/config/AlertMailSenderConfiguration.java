package com.instancescale.alert.config;

import com.instancescale.alert.core.config.AlertCoreConfig;
import com.instancescale.alert.core.mail.AlertEmailSender;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.util.StringUtils;

import java.util.Properties;

/**
 * 邮件通道配置。
 * <p>
 * 当 {@code instancescale.alert.channel=email} 时激活：
 * <ul>
 *   <li>优先使用 Spring Boot 自动配置的 {@link JavaMailSender}</li>
 *   <li>未配置时根据 instancescale.alert.mail 或 spring.mail 属性构建</li>
 * </ul>
 * </p>
 *
 * @author InstanceScale
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "instancescale.alert", name = "channel", havingValue = "email")
@ConditionalOnClass(JavaMailSender.class)
@AutoConfigureAfter(MailSenderAutoConfiguration.class)
@EnableConfigurationProperties(AlertProperties.class)
public class AlertMailSenderConfiguration {

    /**
     * 创建邮件发送器 Bean（当 Spring 未自动配置时）。
     * <p>
     * 从 AlertProperties 和 Spring Environment 中读取 SMTP 配置，
     * 支持 instancescale.alert.mail.* 和 spring.mail.* 两种配置源。
     * </p>
     *
     * @param properties 告警配置属性
     * @param environment Spring 环境
     * @return {@link JavaMailSender} 实例
     * @throws IllegalStateException 当 SMTP 主机未配置时抛出
     */
    @Bean
    @ConditionalOnMissingBean
    public JavaMailSender alertJavaMailSender(AlertProperties properties, Environment environment) {
        AlertProperties.Mail mail = properties.getMail();
        String host = mail.getHost();
        if (!StringUtils.hasText(host)) {
            host = environment.getProperty("spring.mail.host");
        }
        if (!StringUtils.hasText(host)) {
            throw new IllegalStateException(
                    "instancescale.alert.channel=email requires spring.mail.host or instancescale.alert.mail.host");
        }
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(host);
        Integer port = mail.getPort();
        if (port == null) {
            port = environment.getProperty("spring.mail.port", Integer.class, 465);
        }
        sender.setPort(port);
        String username = mail.getUsername();
        if (!StringUtils.hasText(username)) {
            username = environment.getProperty("spring.mail.username");
        }
        if (StringUtils.hasText(username)) {
            sender.setUsername(username);
        }
        String password = mail.getPassword();
        if (!StringUtils.hasText(password)) {
            password = environment.getProperty("spring.mail.password");
        }
        if (StringUtils.hasText(password)) {
            sender.setPassword(password);
        }
        sender.setDefaultEncoding("UTF-8");

        Properties props = sender.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", "true");
        if (mail.isSsl()) {
            props.put("mail.smtp.ssl.enable", "true");
            props.put("mail.smtp.socketFactory.class", "javax.net.ssl.SSLSocketFactory");
            props.put("mail.smtp.socketFactory.port", String.valueOf(port));
        }
        return sender;
    }

    /**
     * 创建告警邮件发送器 Bean。
     *
     * @param properties 告警配置属性
     * @param mailSender 邮件发送器
     * @return {@link AlertEmailSender} 实例
     */
    @Bean
    @ConditionalOnMissingBean
    public AlertEmailSender alertEmailSender(AlertProperties properties, JavaMailSender mailSender) {
        AlertCoreConfig config = AlertCoreConfigFactory.from(properties);
        return new AlertEmailSender(mailSender, config.getMail());
    }
}
