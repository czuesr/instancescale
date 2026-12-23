package com.instancescale.rocketmq.config;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;
import com.instancescale.rocketmq.core.producer.*;
import com.instancescale.rocketmq.template.MQTemplate;
import com.instancescale.rocketmq.template.transaction.TransactionChecker;
import com.instancescale.rocketmq.template.transaction.TransactionListenerAdapter;
import com.instancescale.rocketmq.template.transaction.TransactionalContextMqSender;
import com.instancescale.rocketmq.trace.MessageTracer;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;

/**
 * RocketMQ 自动配置类
 * <p>
 * 在 RocketMQ 官方自动配置之后，注册 instancescale 框架的所有核心 Bean。
 * 包括消息生产者、事务生产者、批量生产者、MQ 模板、事务监听器等。
 * </p>
 *
 * <p>Bean 注册策略：
 * <ul>
 *   <li>所有 Bean 均使用 @ConditionalOnMissingBean，允许业务方自定义覆盖</li>
 *   <li>依赖 RocketMQTemplate（官方 Bean），确保官方自动配置已完成</li>
 *   <li>使用 @ConditionalOnProperty 控制模块总开关</li>
 * </ul>
 * </p>
 *
 * <p>注册的 Bean：
 * <ul>
 *   <li>mqObjectMapper - Jackson 对象映射器（支持 Java 8 时间类型）</li>
 *   <li>MessageProducer - 消息生产者（默认实现）</li>
 *   <li>TransactionalMessageProducer - 事务消息生产者</li>
 *   <li>BatchMessageProducer - 批量消息生产者</li>
 *   <li>MQTemplate - MQ 模板（统一入口）</li>
 *   <li>TransactionalContextMqSender - 带上下文的事务消息发送器</li>
 *   <li>MessageTracer - 消息追踪器</li>
 *   <li>TransactionListenerAdapter - 事务消息监听器</li>
 * </ul>
 * </p>
 */
@Slf4j
@AutoConfiguration(after = org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration.class)
@ConditionalOnClass(RocketMQTemplate.class)
@ConditionalOnProperty(prefix = "instancescale.rocketmq", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RocketMQAutoConfiguration {
    @PostConstruct
    public void init() {
        log.info("[MQ] RocketMQ 组件初始化完成");
    }

    /**
     * 发送重试调度器。始终注册并由容器 {@code shutdown}，避免
     * {@code send-retry.enabled=false} 时 producer 临时创建的池无法关闭。
     */
    @Bean(name = "instancescaleMqSendRetryScheduler", destroyMethod = "shutdown")
    @ConditionalOnMissingBean(name = "instancescaleMqSendRetryScheduler")
    public ScheduledExecutorService instancescaleMqSendRetryScheduler() {
        return newSendRetryScheduler();
    }

    /**
     * 创建有界单线程调度池，避免 {@code Executors} 工厂带来的无界队列风险。
     */
    static ScheduledExecutorService newSendRetryScheduler() {
        ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(1, r -> {
            Thread t = new Thread(r, "mq-send-retry");
            t.setDaemon(true);
            return t;
        });
        scheduler.setRemoveOnCancelPolicy(true);
        return scheduler;
    }

    @Bean
    @ConditionalOnMissingBean(name = "mqObjectMapper")
    public ObjectMapper mqObjectMapper() {
        // Jackson 3 内置 Java Time 支持；关闭时间戳输出以保持 ISO-8601 字符串
        return JsonMapper.builder()
                .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();
    }

    @Bean
    @ConditionalOnBean(RocketMQTemplate.class)
    @ConditionalOnMissingBean(MessageProducer.class)
    public MessageProducer messageProducer(RocketMQTemplate rocketMQTemplate,
                                           ObjectMapper mqObjectMapper,
                                           RocketMQProperties properties,
                                           @Qualifier("instancescaleMqSendRetryScheduler")
                                           ObjectProvider<ScheduledExecutorService> schedulerProvider) {
        // 限定本模块调度器，避免误注入容器里其他 ScheduledExecutorService
        ScheduledExecutorService mqSendRetryScheduler = schedulerProvider.getIfAvailable(
                RocketMQAutoConfiguration::newSendRetryScheduler);
        log.info("[MQ]: 创建消息生产者");
        return new DefaultMessageProducer(rocketMQTemplate, mqObjectMapper, properties, mqSendRetryScheduler);
    }

    @Bean
    @ConditionalOnBean(RocketMQTemplate.class)
    @ConditionalOnMissingBean(TransactionalMessageProducer.class)
    public TransactionalMessageProducer transactionalMessageProducer(
            RocketMQTemplate rocketMQTemplate,
            ObjectMapper mqObjectMapper,
            ObjectProvider<List<TransactionChecker>> checkersProvider) {
        log.info("[MQ]: 创建事务消息生产者");
        List<TransactionChecker> checkers = checkersProvider.getIfAvailable();
        return new DefaultTransactionalMessageProducer(rocketMQTemplate, mqObjectMapper, checkers);
    }

    @Bean
    @ConditionalOnBean(RocketMQTemplate.class)
    @ConditionalOnMissingBean(BatchMessageProducer.class)
    public BatchMessageProducer batchMessageProducer(RocketMQTemplate rocketMQTemplate,
                                                     ObjectMapper mqObjectMapper,
                                                     RocketMQProperties properties) {
        log.info("[MQ]: 创建批量消息生产者");
        return new BatchMessageProducer(rocketMQTemplate, mqObjectMapper, properties);
    }

    @Bean
    @ConditionalOnBean({MessageProducer.class, TransactionalMessageProducer.class, BatchMessageProducer.class})
    @ConditionalOnMissingBean
    public MQTemplate mqTemplate(MessageProducer messageProducer,
                                 TransactionalMessageProducer transactionalMessageProducer,
                                 BatchMessageProducer batchMessageProducer) {
        log.info("[MQ]: 创建 MQ 模板");
        return new MQTemplate(messageProducer, transactionalMessageProducer, batchMessageProducer);
    }

    @Bean
    @ConditionalOnMissingBean
    public TransactionalContextMqSender transactionContextMqSender(MQTemplate mqTemplate) {
        return new TransactionalContextMqSender(mqTemplate);
    }

    @Bean
    @ConditionalOnMissingBean
    public MessageTracer messageTracer() {
        return new MessageTracer();
    }

    @Configuration
    @ConditionalOnBean(RocketMQTemplate.class)
    static class TransactionConfiguration {

        @Bean
        @ConditionalOnMissingBean
        public TransactionListenerAdapter transactionListenerAdapter(
                ObjectMapper mqObjectMapper,
                ObjectProvider<List<TransactionChecker>> checkersProvider) {
            log.info("[MQ]: 创建事务消息监听器");
            List<TransactionChecker> checkers = checkersProvider.getIfAvailable();
            return new TransactionListenerAdapter(mqObjectMapper, checkers);
        }
    }
}
