package com.instancescale.alert.core.dedup;

import com.instancescale.alert.core.config.AlertCoreConfig;
import com.instancescale.alert.core.model.AlertEvent;
import com.instancescale.alert.core.model.AlertStatus;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 告警去重服务。
 * <p>
 * 基于指纹（fingerprint）和时间窗口的去重机制，
 * 防止同一告警在短时间内重复发送通知。
 * 恢复告警（RESOLVED）始终发送，不受去重限制。
 * </p>
 *
 * @author InstanceScale
 */
public class AlertDedupService {

    /** 是否启用去重 */
    private final boolean enabled;
    /** 去重窗口大小（秒） */
    private final int windowSeconds;
    /** 上次发送时间记录，键为指纹，值为上次发送时间 */
    private final Map<String, Instant> lastSent = new ConcurrentHashMap<>();

    /**
     * 构造函数。
     *
     * @param config 去重配置
     */
    public AlertDedupService(AlertCoreConfig.DedupConfig config) {
        this.enabled = config != null && config.isEnabled();
        this.windowSeconds = config != null && config.getWindowSeconds() > 0 ? config.getWindowSeconds() : 300;
    }

    /**
     * @return true 表示应跳过发送（去重命中），恢复告警始终发送
     */
    public boolean shouldSkip(AlertEvent event) {
        if (!enabled || event.getStatus() == AlertStatus.RESOLVED) {
            return false;
        }

        String key = event.fingerprintOrDefault();
        Instant now = Instant.now();
        Instant previous = lastSent.put(key, now);
        if (previous == null) {
            return false;
        }

        return previous.plusSeconds(windowSeconds).isAfter(now);
    }

    /**
     * 清理过期的去重记录。
     * <p>
     * 移除发送时间超过 2 倍去重窗口的记录，防止 ConcurrentHashMap 无限增长。
     * </p>
     */
    public void cleanup() {
        Instant threshold = Instant.now().minusSeconds(windowSeconds * 2L);
        lastSent.entrySet().removeIf(e -> e.getValue().isBefore(threshold));
    }
}
