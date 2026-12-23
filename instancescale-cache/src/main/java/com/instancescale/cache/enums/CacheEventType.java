package com.instancescale.cache.enums;

/**
 * 缓存事件类型枚举
 *
 * <p>定义缓存失效消息的两种操作类型：</p>
 * <ul>
 *   <li><b>EVICT</b> - 失效单个缓存 key，需要携带具体的 cacheKey</li>
 *   <li><b>CLEAR</b> - 清空整个缓存区域，cacheKey 为 null</li>
 * </ul>
 *
 * @see com.instancescale.cache.sync.CacheInvalidateEvent
 */
public enum CacheEventType {
    /** 单个 key 失效：精确清除指定缓存条目 */
    EVICT,
    /** 整个缓存清空：清除该缓存名称下的所有条目 */
    CLEAR
}
