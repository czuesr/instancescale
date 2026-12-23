package com.instancescale.cache.sync;

import com.instancescale.cache.enums.CacheEventType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;
import java.util.UUID;

/**
 * 缓存失效事件
 *
 * <p>通过 RocketMQ 在多个应用实例之间传递的缓存失效消息载体。
 * 当一个实例的本地缓存发生变更时，会构建此事件发送到 MQ，
 * 其他实例收到后根据事件类型执行相应的缓存清理操作。</p>
 *
 * <p>事件包含以下信息：</p>
 * <ul>
 *   <li>eventType - 事件类型：EVICT（单 key 失效）或 CLEAR（清空整个缓存）</li>
 *   <li>cacheName - 缓存名称，对应 Spring Cache 的缓存名</li>
 *   <li>cacheKey - 缓存 key，仅 EVICT 事件有效，CLEAR 事件为 null</li>
 *   <li>sourceInstanceId - 来源实例 ID，消费端用于过滤自身消息</li>
 * </ul>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CacheInvalidateEvent implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 事件类型：EVICT（失效单个 key）或 CLEAR（清空整个缓存） */
    private CacheEventType eventType;

    /** 缓存名称，对应 Spring @Cacheable 注解中的缓存名 */
    private String cacheName;

    /** 缓存 key，仅 EVICT 事件有值，CLEAR 事件为 null */
    private Object cacheKey;

    /** 来源实例 ID（UUID），消费端用于过滤自身发送的消息 */
    private String sourceInstanceId;

    /**
     * 创建单个 key 失效事件
     *
     * @param cacheName  缓存名称
     * @param cacheKey   需要失效的缓存 key
     * @param instanceId 发送方实例 ID
     * @return 缓存失效事件对象
     */
    public static CacheInvalidateEvent evict(String cacheName, Object cacheKey, String instanceId) {
        return new CacheInvalidateEvent(CacheEventType.EVICT, cacheName, cacheKey, instanceId);
    }

    /**
     * 创建整个缓存清空事件
     *
     * @param cacheName  缓存名称
     * @param instanceId 发送方实例 ID
     * @return 缓存清空事件对象（cacheKey 为 null）
     */
    public static CacheInvalidateEvent clear(String cacheName, String instanceId) {
        return new CacheInvalidateEvent(CacheEventType.CLEAR, cacheName, null, instanceId);
    }
}
