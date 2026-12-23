package com.instancescale.trace;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 链路追踪配置属性类。
 * <p>
 * 绑定 {@code instancescale.trace.*} 前缀的配置项，
 * 控制链路追踪的开关、Header 名称、响应头回写等行为。
 * </p>
 * <p>
 * 配置示例：
 * <pre>
 * instancescale:
 *   trace:
 *     enabled: true
 *     header-name: X-Trace-Id
 *     write-response-header: true
 *     inherit: true
 *     exclude-paths:
 *       - /actuator
 * </pre>
 * </p>
 *
 * @author InstanceScale
 */
@Data
@ConfigurationProperties(prefix = TraceProperties.PREFIX)
public class TraceProperties {

    /** 配置属性前缀：instancescale.trace */
    public static final String PREFIX = "instancescale.trace";

    /** Header 名称配置属性的完整键名 */
    public static final String HEADER_PROPERTY = PREFIX + ".header-name";

    /** 是否启用链路追踪，默认 true */
    private boolean enabled = true;

    /** 透传 Header 名称，默认 "X-Trace-Id" */
    private String headerName = TraceContext.DEFAULT_HEADER_NAME;

    /** 是否在响应头中回写 traceId，默认 true */
    private boolean writeResponseHeader = true;

    /** 是否允许继承上游传入的 traceId，默认 true；设为 false 则一律重新生成 */
    private boolean inherit = true;

    /** 不参与链路过滤的请求路径前缀（如 /actuator），匹配的请求将跳过 traceId 生成 */
    private String[] excludePaths = {"/actuator"};
}
