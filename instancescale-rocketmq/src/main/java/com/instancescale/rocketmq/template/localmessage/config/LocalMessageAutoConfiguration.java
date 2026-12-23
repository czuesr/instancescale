package com.instancescale.rocketmq.template.localmessage.config;

import tools.jackson.databind.ObjectMapper;
import com.instancescale.rocketmq.core.producer.MessageProducer;
import com.instancescale.rocketmq.template.localmessage.core.JsonLocalMessageSerializer;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageFailedHandler;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageRepository;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageSerializer;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageTemplate;
import com.instancescale.rocketmq.template.localmessage.task.LocalMessageCompensationTask;
import com.instancescale.rocketmq.template.localmessage.task.LocalMessageRelayTask;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * 本地消息表自动配置类
 * <p>
 * 当 instancescale.rocketmq.local-message.enabled=true 时，自动创建本地消息表相关 Bean。
 * 包括序列化器、模板、中继任务和补偿任务。
 * </p>
 *
 * <p>条件装配：
 * <ul>
 *   <li>配置 instancescale.rocketmq.local-message.enabled=true（默认不启用）</li>
 *   <li>所有 Bean 使用 @ConditionalOnMissingBean，允许业务方自定义覆盖</li>
 * </ul>
 * </p>
 *
 * <p>注册的 Bean：
 * <ul>
 *   <li>LocalMessageSerializer - 消息序列化器（默认 JSON）</li>
 *   <li>LocalMessageTemplate - 本地消息模板（业务方使用入口）</li>
 *   <li>LocalMessageRelayTask - 中继定时任务（将 PENDING 消息发送到 MQ）</li>
 *   <li>LocalMessageCompensationTask - 补偿定时任务（将卡住的消息标记为 FAILED）</li>
 *   <li>LocalMessageFailedHandler - 可选，FAILED 落库后的业务补偿回调（零个或多个）</li>
 * </ul>
 * </p>
 *
 * <p>依赖 Bean：
 * <ul>
 *   <li>ObjectMapper - Jackson 对象映射器</li>
 *   <li>MessageProducer - 消息生产者</li>
 *   <li>LocalMessageRepository - 本地消息仓储（业务方必须实现）</li>
 * </ul>
 * </p>
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "instancescale.rocketmq.local-message", name = "enabled", havingValue = "true", matchIfMissing = false)
public class LocalMessageAutoConfiguration {

    /**
     * 创建消息序列化器 Bean
     * <p>基于 Jackson 的 JSON 序列化/反序列化实现。</p>
     *
     * @param objectMapper Jackson 对象映射器
     * @return LocalMessageSerializer 实例
     */
    @Bean
    @ConditionalOnMissingBean
    public LocalMessageSerializer localMessageSerializer(ObjectMapper objectMapper) {
        return new JsonLocalMessageSerializer(objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public LocalMessageTemplate localMessageTemplate(LocalMessageRepository repository,
                                                     LocalMessageSerializer serializer,
                                                     ObjectMapper objectMapper,
                                                     ObjectProvider<LocalMessageRelayTask> relayTask) {
        return new LocalMessageTemplate(repository, serializer, objectMapper, relayTask);
    }

    @Bean
    @ConditionalOnMissingBean
    public LocalMessageRelayTask localMessageRelayTask(LocalMessageRepository repository,
                                                       MessageProducer messageProducer,
                                                       LocalMessageSerializer serializer,
                                                       ObjectProvider<LocalMessageFailedHandler> failedHandlers) {
        return new LocalMessageRelayTask(repository, messageProducer, serializer, failedHandlers);
    }

    @Bean
    @ConditionalOnMissingBean
    public LocalMessageCompensationTask localMessageCompensationTask(LocalMessageRepository repository,
                                                                     ObjectProvider<LocalMessageFailedHandler> failedHandlers) {
        return new LocalMessageCompensationTask(repository, failedHandlers);
    }
}