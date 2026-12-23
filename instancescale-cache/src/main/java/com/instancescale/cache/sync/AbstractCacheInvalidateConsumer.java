package com.instancescale.cache.sync;

import com.instancescale.cache.core.FallbackCache;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

/**
 * 缓存失效消息消费者（抽象基类）
 *
 * <p>实现 RocketMQListener 接口，监听缓存失效事件消息。
 * 收到消息后根据事件类型执行对应的缓存清理操作：
 * <ul>
 *   <li>EVICT - 清除本地缓存中的单个 key</li>
 *   <li>CLEAR - 清空本地缓存的所有数据</li>
 * </ul>
 *
 * <p>关键设计：</p>
 * <ul>
 *   <li><b>消息过滤</b>：通过比较 sourceInstanceId 与本地 producer 的 instanceId，
 *       过滤掉自身实例发送的消息，避免"自己通知自己"</li>
 *   <li><b>双层缓存支持</b>：识别 FallbackCache 类型，仅清除本地 Caffeine 缓存，
 *       不影响 Redis（因为 Redis 本身就是共享的）</li>
 *   <li><b>异常隔离</b>：单条消息处理失败不影响后续消息的消费</li>
 * </ul>
 *
 * <p>子类需实现具体的 MQ 监听器配置（如 @RocketMQMessageListener 注解）。</p>
 */
@Slf4j
public abstract class AbstractCacheInvalidateConsumer implements RocketMQListener<CacheInvalidateEvent> {

    /** Spring CacheManager，用于获取指定名称的 Cache 实例 */
    private final CacheManager cacheManager;

    /** 缓存失效消息生产者，用于获取当前实例 ID 以过滤自身消息 */
    private final CacheInvalidateProducer producer;

    /**
     * 构造函数
     *
     * @param cacheManager Spring CacheManager，用于获取缓存实例
     * @param producer     消息生产者，用于获取实例 ID 进行消息过滤
     */
    protected AbstractCacheInvalidateConsumer(CacheManager cacheManager, CacheInvalidateProducer producer) {
        this.cacheManager = cacheManager;
        this.producer = producer;
        log.info("CacheInvalidateConsumer 初始化完成，CacheManager: {}", cacheManager.getClass().getSimpleName());
    }

    /**
     * MQ 消息回调入口
     *
     * <p>处理流程：</p>
     * <ol>
     *   <li>校验消息非空</li>
     *   <li>过滤自身实例发送的消息（避免回环）</li>
     *   <li>根据事件类型执行缓存清理</li>
     * </ol>
     *
     * @param event 缓存失效事件
     */
    @Override
    public void onMessage(CacheInvalidateEvent event) {
        if (event == null) {
            return;
        }
        log.info("[MQ接收] 收到缓存失效消息：eventType={}, cacheName={}, key={}",
                event.getEventType(), event.getCacheName(), event.getCacheKey());

        // 过滤自身实例发送的消息，避免回环
        if (producer != null && producer.getInstanceId().equals(event.getSourceInstanceId())) {
            log.debug("忽略来自其他实例的消息");
            return;
        }

        try {
            processEvent(event);
        } catch (Exception e) {
            log.error("[MQ接收] 处理缓存失效消息失败：{}", e.getMessage(), e);
        }
    }

    /**
     * 根据事件类型分发处理
     *
     * @param event 缓存失效事件
     */
    private void processEvent(CacheInvalidateEvent event) {
        String cacheName = event.getCacheName();
        // 从 CacheManager 获取对应的 Cache 实例
        Cache cache = cacheManager.getCache(cacheName);

        if (cache == null) {
            log.warn("[MQ接收] 缓存 {} 不存在", cacheName);
            return;
        }

        // 根据事件类型分发：EVICT 清除单个 key，CLEAR 清空整个缓存
        switch (event.getEventType()) {
            case EVICT -> handleEvict(cache, cacheName, event.getCacheKey());
            case CLEAR -> handleClear(cache, cacheName);
        }
    }

    /**
     * 处理单个 key 失效事件
     *
     * <p>如果是 FallbackCache（双层缓存），仅清除本地 Caffeine 缓存，
     * 因为 Redis 是共享存储，无需清除。如果是普通 Cache，则直接 evict。</p>
     *
     * @param cache     Spring Cache 实例
     * @param cacheName 缓存名称（用于日志）
     * @param key       需要失效的缓存 key
     */
    private void handleEvict(Cache cache, String cacheName, Object key) {
        if (cache instanceof FallbackCache fallbackCache) {
            // 双层缓存：仅清除本地 Caffeine 缓存，Redis 由写入方负责
            fallbackCache.invalidateLocalCache(key);
        } else {
            // 普通缓存：直接执行 evict
            cache.evict(key);
        }
        log.info("[MQ接收] 缓存已清理：cacheName={}, key={}", cacheName, key);
    }

    /**
     * 处理整个缓存清空事件
     *
     * <p>与 handleEvict 类似，区分 FallbackCache 和普通 Cache 的处理方式。</p>
     *
     * @param cache     Spring Cache 实例
     * @param cacheName 缓存名称（用于日志）
     */
    private void handleClear(Cache cache, String cacheName) {
        if (cache instanceof FallbackCache fallbackCache) {
            // 双层缓存：仅清空本地 Caffeine 缓存
            fallbackCache.clearLocalCache();
        } else {
            // 普通缓存：直接 clear
            cache.clear();
        }
        log.info("[MQ接收] 缓存已清空：cacheName={}", cacheName);
    }
}
