package com.instancescale.common.whitelist;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 白名单 Redis 读取端配置属性类。
 * <p>
 * 通过 {@code instancescale.whitelist.redis.*} 配置前缀绑定，用于控制白名单从 Redis
 * 读取和缓存的行为。
 * </p>
 *
 * <h3>配置示例</h3>
 * <pre>
 * instancescale:
 *   whitelist:
 *     redis:
 *       enabled: true
 *       key-prefix: "whitelist:gateway"
 *       refresh-interval-ms: 5000
 *       static-fallback:
 *         - "/api/v1/public/health"
 *         - "/api/v1/public/config"
 * </pre>
 *
 * @author InstanceScale
 */
@Data
@ConfigurationProperties(prefix = "instancescale.whitelist.redis")
public class WhitelistRedisProperties {

    /** 是否启用 Redis 白名单读取功能，默认 false */
    private boolean enabled = false;

    /** Redis Key 前缀，用于区分不同环境或网关的白名单数据 */
    private String keyPrefix = "";

    /** 白名单从 Redis 刷新的间隔时间（毫秒），默认 5000ms */
    private long refreshIntervalMs = 5000L;

    /**
     * 静态兜底白名单路径列表。
     * <p>
     * 当 Redis 中没有数据或扫描器未发现公开 API 时，使用此列表作为兜底。
     * 适用于 health check、配置接口等始终需要公开访问的路径。
     * </p>
     */
    private List<String> staticFallback = new ArrayList<>();
}
