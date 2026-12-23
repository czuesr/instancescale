package com.instancescale.rocketmq.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.PriorityOrdered;
import org.springframework.util.StringUtils;

/**
 * RocketMQ 生产者资源配置器
 * <p>
 * 实现 BeanPostProcessor 接口，在 RocketMQTemplate Bean 初始化之前，
 * 根据 {@link RocketMQProperties.ClientResourceConfig} 配置底层 DefaultMQProducer 的参数。
 * </p>
 *
 * <p>可配置参数：
 * <ul>
 *   <li>instanceName - 实例名称（同一 JVM 内唯一）</li>
 *   <li>clientCallbackExecutorThreads - 回调线程数（影响异步发送性能）</li>
 *   <li>pollNameServerIntervalMs - NameServer 轮询间隔</li>
 *   <li>heartbeatBrokerIntervalMs - Broker 心跳间隔</li>
 *   <li>sendMessageWithVipChannel - 是否使用 VIP 通道</li>
 *   <li>asyncBackpressureEnabled - 异步背压开关</li>
 *   <li>asyncBackpressureMaxInFlight - 异步背压最大在途消息数</li>
 * </ul>
 * </p>
 *
 * <p>优先级：实现 PriorityOrdered 接口，确保在其他 BeanPostProcessor 之前执行。</p>
 */
@Slf4j
public class RocketMQProducerResourceConfigurer implements BeanPostProcessor, PriorityOrdered {

    private final ObjectProvider<RocketMQProperties> instancescaleRocketMQPropertiesProvider;

    public RocketMQProducerResourceConfigurer(
            ObjectProvider<RocketMQProperties> instancescaleRocketMQPropertiesProvider) {
        this.instancescaleRocketMQPropertiesProvider = instancescaleRocketMQPropertiesProvider;
    }

    /**
     * Bean 初始化前置处理
     * <p>识别 RocketMQTemplate 类型的 Bean 并应用客户端资源配置。</p>
     */
    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) throws BeansException {
        // 仅处理 RocketMQTemplate 类型的 Bean
        if (!(bean instanceof RocketMQTemplate rocketMQTemplate)) {
            return bean;
        }

        RocketMQProperties rocketMQProperties = instancescaleRocketMQPropertiesProvider.getObject();
        RocketMQProperties.ClientResourceConfig client = rocketMQProperties.getClient();
        // 未启用客户端资源配置时直接返回
        if (client == null || !client.isEnabled()) {
            return bean;
        }

        DefaultMQProducer producer = rocketMQTemplate.getProducer();
        if (producer == null) {
            return bean;
        }

        // 应用客户端资源配置到 DefaultMQProducer
        applyClientResourceConfig(producer, client);
        return bean;
    }

    /**
     * 将客户端资源配置应用到 DefaultMQProducer
     * <p>
     * 逐项检查配置是否有效，有效则设置到 producer 上。
     * 异步背压配置会检查回调线程数，避免单线程时启用背压导致死锁。
     * </p>
     *
     * <p>配置项说明：
     * <ul>
     *   <li>instanceName - 实例名称（同一 JVM 内唯一，用于区分不同生产者）</li>
     *   <li>clientCallbackExecutorThreads - 回调线程数（影响异步发送性能）</li>
     *   <li>pollNameServerIntervalMs - NameServer 轮询间隔（发现新 Broker）</li>
     *   <li>heartbeatBrokerIntervalMs - Broker 心跳间隔（保持连接）</li>
     *   <li>sendMessageWithVipChannel - 是否使用 VIP 通道（快速通道）</li>
     *   <li>asyncBackpressureEnabled - 异步背压开关（防止异步发送积压）</li>
     *   <li>asyncBackpressureMaxInFlight - 异步背压最大在途消息数</li>
     * </ul>
     * </p>
     *
     * <p>异步背压安全检查：
     * 当 clientCallbackExecutorThreads <= 1 时，启用背压可能导致死锁（回调线程被阻塞，无法处理新消息）。
     * 此时跳过背压配置并记录警告日志。
     * </p>
     *
     * @param producer DefaultMQProducer 实例
     * @param client   客户端资源配置
     */
    static void applyClientResourceConfig(DefaultMQProducer producer, RocketMQProperties.ClientResourceConfig client) {
        if (StringUtils.hasText(client.getInstanceName())) {
            producer.setInstanceName(client.getInstanceName().trim());
            log.info("[MQ-Client] producer instanceName={}", producer.getInstanceName());
        }
        if (client.getClientCallbackExecutorThreads() != null && client.getClientCallbackExecutorThreads() > 0) {
            producer.setClientCallbackExecutorThreads(client.getClientCallbackExecutorThreads());
            log.info("[MQ-Client] producer clientCallbackExecutorThreads={}", client.getClientCallbackExecutorThreads());
        }
        if (client.getPollNameServerIntervalMs() != null && client.getPollNameServerIntervalMs() > 0) {
            producer.setPollNameServerInterval(client.getPollNameServerIntervalMs());
            log.info("[MQ-Client] producer pollNameServerInterval={}ms", client.getPollNameServerIntervalMs());
        }
        if (client.getHeartbeatBrokerIntervalMs() != null && client.getHeartbeatBrokerIntervalMs() > 0) {
            producer.setHeartbeatBrokerInterval(client.getHeartbeatBrokerIntervalMs());
            log.info("[MQ-Client] producer heartbeatBrokerInterval={}ms", client.getHeartbeatBrokerIntervalMs());
        }
        if (client.getSendMessageWithVipChannel() != null) {
            producer.setSendMessageWithVIPChannel(client.getSendMessageWithVipChannel());
            log.info("[MQ-Client] producer sendMessageWithVIPChannel={}", client.getSendMessageWithVipChannel());
        }

        // 异步背压配置：防止异步发送积压，但需确保回调线程数 > 1
        if (Boolean.TRUE.equals(client.getAsyncBackpressureEnabled())) {
            Integer cb = client.getClientCallbackExecutorThreads();
            if (cb != null && cb <= 1) {
                // 单线程回调 + 背压 = 潜在死锁风险，跳过配置
                log.warn("[MQ-Client] 已跳过异步背压, clientCallbackExecutorThreads={} 时与背压同时使用易导致异步发送阻塞/死锁, 请增大回调线程或关闭 async-backpressure-enabled", cb);
            } else {
                int maxFlight = client.getAsyncBackpressureMaxInFlight() != null && client.getAsyncBackpressureMaxInFlight() > 0
                        ? client.getAsyncBackpressureMaxInFlight() : 1;
                producer.setEnableBackpressureForAsyncMode(true);
                producer.setBackPressureForAsyncSendNum(maxFlight);
                log.info("[MQ-Client] producer async backpressure enabled, maxInFlight={}", maxFlight);
            }
        }
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
