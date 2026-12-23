package com.instancescale.userlog.config;

import com.instancescale.rocketmq.config.RocketMQProperties;
import com.instancescale.rocketmq.template.MQTemplate;
import com.instancescale.userlog.aspect.UserLogAspect;
import com.instancescale.userlog.sender.LoggingUserLogSender;
import com.instancescale.userlog.sender.RocketMQUserLogSender;
import com.instancescale.userlog.sender.UserLogSender;
import com.instancescale.userlog.spel.UserLogExpressionEvaluator;
import org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import jakarta.annotation.PostConstruct;

/**
 * 用户操作日志自动配置类
 * ============================================================
 * Spring Boot 自动装配入口，负责根据 classpath 和配置条件装配所有日志组件。
 *
 * 装配策略（条件化 Bean 注册）：
 * ┌──────────────────────────────────────────────────────────┐
 * │  1. @ConditionalOnProperty 控制整个模块是否启用              │
 * │     prefix="instancescale.userlog", name="enabled"              │
 * │     matchIfMissing=true → 默认启用                         │
 * │                                                          │
 * │  2. RocketMQ 发送器优先级最高：                              │
 * │     @ConditionalOnClass(MQTemplate.class) +               │
 * │     @ConditionalOnProperty(mq.type=rocketmq) +           │
 * │     @ConditionalOnBean({MQTemplate, RocketMQProperties}) │
 * │     → 三个条件同时满足时注册 RocketMQUserLogSender          │
 * │                                                          │
 * │  3. 无 MQ 时降级到 LoggingUserLogSender                    │
 * │     @ConditionalOnMissingBean(UserLogSender.class)        │
 * │     → 日志仅输出到控制台，不持久化                           │
 * └──────────────────────────────────────────────────────────┘
 *
 * 异步 vs 同步日志投递：
 * - RocketMQ 方式：通过 MQTemplate.sendAsync() 异步发送，不阻塞业务线程
 * - Logging 方式：直接 log.info() 输出，同步写入日志框架（由 logback/appender 控制异步）
 * - 延迟发送：RocketMQUserLogSender.sendDelay() 支持定时延迟投递
 */
@AutoConfiguration
@AutoConfigureAfter(RocketMQAutoConfiguration.class)
@EnableConfigurationProperties(UserLogProperties.class)
@ConditionalOnProperty(prefix = "instancescale.userlog", name = "enabled", havingValue = "true", matchIfMissing = true)
public class UserLogAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(UserLogAutoConfiguration.class);

    /** Spring 应用名称，作为日志来源服务标识的默认值 */
    @Value("${spring.application.name:unknown}")
    private String applicationName;

    @Autowired
    private UserLogProperties properties;

    /**
     * 初始化服务名称
     * 若用户未在配置文件中指定 instancescale.userlog.service-name，
     * 则自动使用 spring.application.name，确保日志中 sourceService 字段有值。
     */
    @PostConstruct
    public void initServiceName() {
        // 自动回退：若用户未配置 instancescale.userlog.service-name，
        // 使用 spring.application.name 作为日志来源服务标识
        // 确保每条日志的 sourceService 字段都有明确的服务名称
        if (properties.getServiceName() == null || properties.getServiceName().isEmpty()) {
            properties.setServiceName(applicationName);
        }
    }

    /**
     * 注册 SpEL 表达式求值器
     * 用于解析 @UserLog 注解中的 desc、businessId、condition 等 SpEL 表达式。
     * 注入 BeanFactory 以支持表达式中调用 Spring Bean 方法（如 @beanName.method()）。
     */
    @Bean
    @ConditionalOnMissingBean
    public UserLogExpressionEvaluator userLogExpressionEvaluator(BeanFactory beanFactory) {
        return new UserLogExpressionEvaluator(beanFactory);
    }

    /**
     * 注册核心日志切面
     * 这是整个模块的 AOP 切面 Bean，拦截所有标注 @UserLog 的方法。
     * @ConditionalOnMissingBean 允许用户自定义切面覆盖默认实现。
     */
    @Bean
    @ConditionalOnMissingBean
    public UserLogAspect userLogAspect(UserLogProperties properties, UserLogSender logSender, UserLogExpressionEvaluator expressionEvaluator) {
        log.info("UserLogAspect initialized for service: {}", properties.getServiceName());
        return new UserLogAspect(properties, logSender, expressionEvaluator);
    }

    /**
     * RocketMQ 日志发送器配置（条件化内部类）
     * 仅当 classpath 中存在 MQTemplate 且配置了 RocketMQ 时才激活。
     * 这是日志持久化的主路径，消息通过异步方式投递到 RocketMQ。
     *
     * 消息流转：UserActionLog → UserActionLogMessage → UserLogMqBody → MQMessage → RocketMQ
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(MQTemplate.class)
    @ConditionalOnProperty(prefix = "instancescale.userlog.mq", name = "type", havingValue = "rocketmq", matchIfMissing = true)
    @ConditionalOnBean({MQTemplate.class, RocketMQProperties.class})
    static class RocketMQSenderConfiguration {

        @Bean
        @ConditionalOnMissingBean
        public UserLogSender userLogSender(MQTemplate mqTemplate, RocketMQProperties rocketMqProperties, UserLogProperties properties) {
            log.info("Using instancescale RocketMQ (async UserLogMqBody) for user action log");
            return new RocketMQUserLogSender(mqTemplate, rocketMqProperties, properties);
        }
    }

    /**
     * 默认日志发送器（无 MQ 时的降级方案）
     * 当 classpath 中没有 MQTemplate 或未配置 RocketMQ 时激活。
     * 日志仅通过 log.info() 输出到控制台/日志文件，不会持久化到数据库。
     * 适用于开发调试环境。
     */
    @Bean
    @ConditionalOnMissingBean
    public UserLogSender defaultUserLogSender() {
        log.warn("No MQ configured, using logging sender for user action log");
        return new LoggingUserLogSender();
    }
}
