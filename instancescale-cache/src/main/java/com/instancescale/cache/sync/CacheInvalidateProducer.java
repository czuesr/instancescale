package com.instancescale.cache.sync;

import com.instancescale.cache.core.RedisHealthChecker;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.lang.Nullable;

import java.util.UUID;

/**
 * 缓存失效消息生产者
 *
 * <p>职责：当本地缓存（Caffeine）发生数据变更时，通过 RocketMQ 广播失效消息，
 * 通知其他应用实例清除各自的本地缓存，实现分布式环境下的缓存一致性。</p>
 *
 * <p>两种工作模式：</p>
 * <ul>
 *   <li><b>Redis 降级模式</b>：Redis 可用时由 Redis 保证一致性，仅在 Redis 故障降级到 Caffeine 后才发送 MQ 消息</li>
 *   <li><b>Caffeine 模式</b>：完全依赖 MQ 进行本地缓存同步，每次变更都发送消息</li>
 * </ul>
 *
 * <p>消息发送策略：通过 instanceId 标识当前实例，消费端收到消息后会过滤掉自身实例发送的消息，
 * 避免"自己通知自己"的无效操作。</p>
 */
@Slf4j
public class CacheInvalidateProducer {

    /** RocketMQ 模板，用于发送缓存失效消息 */
    private final RocketMQTemplate rocketMQTemplate;

    /** Redis 健康检查器，用于判断是否需要发送 MQ 消息（仅降级模式使用） */
    @Nullable
    private final RedisHealthChecker healthChecker;

    /** 当前实例唯一标识（UUID），消费端用于过滤自身消息，避免回环 */
    private final String instanceId;

    /** 缓存失效消息的 RocketMQ topic */
    private final String topic;

    /**
     * 构造函数（Redis 降级模式）
     *
     * <p>当配置了 RedisHealthChecker 时使用此构造函数。
     * 此模式下，Redis 可用时不需要 MQ 同步（Redis 本身就是共享存储），
     * 仅在 Redis 故障时才通过 MQ 广播 Caffeine 缓存变更。</p>
     *
     * @param rocketMQTemplate RocketMQ 消息模板
     * @param healthChecker    Redis 健康检查器，用于判断 Redis 是否可用
     * @param topic            缓存失效消息的 topic
     */
    public CacheInvalidateProducer(RocketMQTemplate rocketMQTemplate, RedisHealthChecker healthChecker, String topic) {
        this.rocketMQTemplate = rocketMQTemplate;
        this.healthChecker = healthChecker;
        this.instanceId = UUID.randomUUID().toString();
        this.topic = topic;
        log.info("CacheInvalidateProducer 初始化（Redis降级模式），实例ID：{}，topic：{}", instanceId, topic);
    }

    /**
     * 构造函数（Caffeine 模式）
     *
     * <p>不依赖 Redis，纯 Caffeine 本地缓存 + MQ 广播模式。
     * 每次缓存变更都会发送 MQ 消息通知其他实例。</p>
     *
     * @param rocketMQTemplate RocketMQ 消息模板
     * @param topic            缓存失效消息的 topic
     */
    public CacheInvalidateProducer(RocketMQTemplate rocketMQTemplate, String topic) {
        this.rocketMQTemplate = rocketMQTemplate;
        this.healthChecker = null;
        this.topic = topic;
        this.instanceId = UUID.randomUUID().toString();
        log.info("CacheInvalidateProducer 初始化（Caffeine模式），实例ID：{}，topic：{}", instanceId, topic);
    }

    /**
     * 获取当前实例的唯一标识
     *
     * @return UUID 格式的实例 ID
     */
    public String getInstanceId() {
        return instanceId;
    }

    /**
     * 发送单个缓存 key 失效消息（降级模式）
     *
     * <p>仅在 Redis 不健康时才发送 MQ 消息。Redis 可用时，所有实例共享同一 Redis，
     * 无需通过 MQ 同步本地缓存。</p>
     *
     * @param cacheName 缓存名称（对应 Spring Cache 的缓存名）
     * @param key       需要失效的缓存 key
     */
    public void sendEvictMessage(String cacheName, Object key) {
        // Redis 健康时，由 Redis 保证一致性，无需发送 MQ 消息
        if (healthChecker != null && healthChecker.isRedisHealthy()) {
            return;
        }
        doSendEvictMessage(cacheName, key);
    }

    /**
     * 发送整个缓存清空消息（降级模式）
     *
     * <p>仅在 Redis 不健康时发送。清空整个缓存区域而非单个 key。</p>
     *
     * @param cacheName 需要清空的缓存名称
     */
    public void sendClearMessage(String cacheName) {
        // Redis 健康时，由 Redis 保证一致性，无需发送 MQ 消息
        if (healthChecker != null && healthChecker.isRedisHealthy()) {
            return;
        }
        doSendClearMessage(cacheName);
    }

    /**
     * 发送单个缓存 key 失效消息（Caffeine 模式，无条件发送）
     *
     * <p>直接发送 MQ 消息，不检查 Redis 健康状态。
     * 适用于纯 Caffeine 缓存场景或显式需要广播的场景。</p>
     *
     * @param cacheName 缓存名称
     * @param key       需要失效的缓存 key
     */
    public void sendEvictMessageForCaffeine(String cacheName, Object key) {
        doSendEvictMessage(cacheName, key);
    }

    /**
     * 发送整个缓存清空消息（Caffeine 模式，无条件发送）
     *
     * @param cacheName 需要清空的缓存名称
     */
    public void sendClearMessageForCaffeine(String cacheName) {
        doSendClearMessage(cacheName);
    }

    /**
     * 实际执行发送缓存失效（evict）消息
     *
     * <p>构建 CacheInvalidateEvent 事件对象，通过 RocketMQ 发送到指定 topic。
     * 消息包含事件类型（EVICT）、缓存名、缓存 key 和来源实例 ID。</p>
     *
     * @param cacheName 缓存名称
     * @param key       需要失效的缓存 key
     */
    private void doSendEvictMessage(String cacheName, Object key) {
        try {
            // 创建失效事件，包含实例 ID 用于消费端过滤自身消息
            CacheInvalidateEvent event = CacheInvalidateEvent.evict(cacheName, key, instanceId);
            rocketMQTemplate.convertAndSend(topic, event);
            log.info("[MQ发送] 缓存失效消息：cacheName={}，key={}", cacheName, key);
        } catch (Exception e) {
            // MQ 发送失败不影响主业务流程，仅记录错误日志
            log.error("[MQ发送] 缓存失效消息发送失败：cacheName={}，key={}", cacheName, key, e);
        }
    }

    /**
     * 实际执行发送缓存清空（clear）消息
     *
     * <p>清空整个缓存区域，适用于缓存命名空间级别的清理。</p>
     *
     * @param cacheName 需要清空的缓存名称
     */
    private void doSendClearMessage(String cacheName) {
        try {
            // 创建清空事件，cacheKey 为 null 表示清空整个缓存
            CacheInvalidateEvent event = CacheInvalidateEvent.clear(cacheName, instanceId);
            rocketMQTemplate.convertAndSend(topic, event);
            log.info("[MQ发送] 缓存清空消息：cacheName={}", cacheName);
        } catch (Exception e) {
            log.error("[MQ发送] 缓存清空消息发送失败：cacheName={}", cacheName, e);
        }
    }
}
