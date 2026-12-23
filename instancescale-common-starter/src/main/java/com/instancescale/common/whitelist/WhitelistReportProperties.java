package com.instancescale.common.whitelist;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 白名单上报端配置属性类。
 * <p>
 * 通过 {@code instancescale.whitelist.report.*} 配置前缀绑定，用于控制白名单
 * 上报到 Redis 的行为，包括 Key 前缀、刷新间隔、静态兜底路径等。
 * </p>
 *
 * <h3>配置示例</h3>
 * <pre>
 * instancescale:
 *   whitelist:
 *     report:
 *       enabled: true
 *       key-prefix: "whitelist:gateway"
 *       refresh-interval-ms: 5000
 *       user-static-fallback:
 *         - "/api/v1/public/user/info"
 *         - "/api/v1/public/user/profile"
 *       admin-static-fallback:
 *         - "/api/v1/admin/system/config"
 *         - "/api/v1/admin/user/management"
 * </pre>
 *
 * @author InstanceScale
 * @see WhitelistRedisReporter
 */
@Data
@ConfigurationProperties(prefix = "instancescale.whitelist.report")
public class WhitelistReportProperties {

    /** 是否启用白名单上报功能，默认 false */
    private boolean enabled = false;

    /** Redis Key 前缀，上报时用于构造 Hash Key */
    private String keyPrefix = "";

    /** 上报间隔时间（毫秒），默认 5000ms */
    private long refreshIntervalMs = 5000L;

    /**
     * 用户级接口的静态兜底白名单路径列表。
     * <p>
     * 无论注解扫描是否发现公开用户接口，这些路径都会被包含在上报数据中。
     * </p>
     */
    private List<String> userStaticFallback = new ArrayList<>();

    /**
     * 管理员级接口的静态兜底白名单路径列表。
     * <p>
     * 无论注解扫描是否发现公开管理员接口，这些路径都会被包含在上报数据中。
     * </p>
     */
    private List<String> adminStaticFallback = new ArrayList<>();
}
