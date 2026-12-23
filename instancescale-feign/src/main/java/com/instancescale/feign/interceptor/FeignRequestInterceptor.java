package com.instancescale.feign.interceptor;

import com.instancescale.feign.statistics.FeignStatisticsCollector;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Feign 请求拦截器（RequestInterceptor）
 * ============================================================
 * 在每次 Feign 调用发送 HTTP 请求前执行，负责：
 * 1. 传递分布式链路追踪 ID（支持 SkyWalking / MDC）
 * 2. 生成 Span ID（用于调用链路的每一跳标识）
 * 3. 标记调用方服务名称（便于下游识别请求来源）
 * 4. 记录请求开始时间（用于计算调用耗时）
 * 5. 触发统计收集器的请求开始记录
 * 6. 若当前线程有 UserContext，转发 userNo / userNickname，并把登录令牌写成 Authorization Bearer
 *
 * OpenFeign 拦截器机制：
 * ┌──────────────────────────────────────────────────────────┐
 * │  1. Feign Client 接口方法调用                              │
 * │  2. Spring Cloud OpenFeign 代理执行                       │
 * │  3. SynchronousMethodHandler.invoke()                    │
 * │  4. ExecuteChain.execute()                                │
 * │  5. RequestInterceptor.apply(template) ← 本类在此介入     │
 * │  6. Client.execute(request, options) → 发送 HTTP 请求     │
 * │  7. ResponseInterceptor.intercept() ← 响应拦截器介入      │
 * └──────────────────────────────────────────────────────────┘
 *
 * 请求头传播：
 * - X-Trace-Id:   分布式链路追踪 ID（从 MDC 获取或生成 UUID）
 * - X-Span-Id:    当前调用跨度 ID（16 位 UUID）
 * - X-Request-Start-Time: 请求开始时间戳（毫秒）
 * - X-Caller-Service:   调用方服务名称（双写，兼容不同网关）
 * - X-Caller-Application: 调用方应用名称（双写）
 *
 * @author instancescale
 */
@Slf4j
public class FeignRequestInterceptor implements RequestInterceptor {

    /** 链路追踪 ID 请求头 */
    private static final String TRACE_ID_HEADER = "X-Trace-Id";
    /** 跨度 ID 请求头 */
    private static final String SPAN_ID_HEADER = "X-Span-Id";
    /** 请求开始时间戳请求头 */
    private static final String REQUEST_START_TIME = "X-Request-Start-Time";
    /** 调用方服务名称请求头 */
    private static final String CALLER_SERVICE = "X-Caller-Service";
    /** 调用方应用名称请求头（双写，部分网关会使用不同的头） */
    private static final String CALLER_APPLICATION = "X-Caller-Application";
    /** 网关共享令牌，下游据此拒绝伪造的 userNo */
    private static final String GATEWAY_TOKEN_HEADER = "X-InstanceScale-Gateway-Token";
    private static final String LEGACY_GATEWAY_TOKEN_HEADER = "X-Sy-Gateway-Token";

    /** 统计收集器（可选注入，用于记录请求开始事件） */
    private final FeignStatisticsCollector statisticsCollector;

    /** 调用方服务名称（本服务的 spring.application.name） */
    private final String callerServiceName;

    /** {@code instancescale.security.gateway-token}; blank skips the header (dev). */
    private final String gatewayToken;

    public FeignRequestInterceptor(FeignStatisticsCollector statisticsCollector) {
        this(statisticsCollector, "unknown", "");
    }

    public FeignRequestInterceptor(FeignStatisticsCollector statisticsCollector, String callerServiceName) {
        this(statisticsCollector, callerServiceName, "");
    }

    public FeignRequestInterceptor(FeignStatisticsCollector statisticsCollector, String callerServiceName, String gatewayToken) {
        this.statisticsCollector = statisticsCollector;
        this.callerServiceName = StringUtils.hasText(callerServiceName) ? callerServiceName.trim() : "unknown";
        this.gatewayToken = StringUtils.hasText(gatewayToken) ? gatewayToken.trim() : "";
    }

    /**
     * 拦截 Feign 请求，添加追踪头和统计信息
     * 每次 Feign 调用都会执行此方法。
     *
     * @param template 请求模板（可修改的 HTTP 请求对象）
     */
    /**
     * 拦截 Feign 请求，添加追踪头和统计信息
     * 【OpenFeign 拦截器机制】每次 Feign 调用都会执行此方法
     *
     * 执行时机：
     * 1. Feign Client 接口方法调用
     * 2. Spring Cloud OpenFeign 代理执行
     * 3. SynchronousMethodHandler.invoke()
     * 4. ExecuteChain.execute()
     * 5. RequestInterceptor.apply(template) ← 本类在此介入
     * 6. Client.execute(request, options) → 发送 HTTP 请求
     * 7. ResponseInterceptor.intercept() ← 响应拦截器介入
     *
     * 请求头注入：
     * - X-Trace-Id:       分布式链路追踪 ID（从 MDC 获取或生成 UUID）
     * - X-Span-Id:        当前调用跨度 ID（16 位 UUID，标识本次调用在链路中的位置）
     * - X-Request-Start-Time: 请求开始时间戳（毫秒），响应拦截器计算耗时用
     * - X-Caller-Service: 调用方服务名称（下游识别请求来源）
     * - X-Caller-Application: 调用方应用名称（双写，部分网关使用不同头）
     */
    @Override
    public void apply(RequestTemplate template) {
        // 传递链路追踪 ID：优先从 MDC 获取（日志框架已设置），否则生成新 ID
        // MDC 中的 traceId 通常由 SkyWalking/Zipkin 等链路追踪框架设置
        String traceId = MDC.get("traceId");
        if (traceId == null) {
            traceId = UUID.randomUUID().toString().replace("-", "");
        }
        template.header(TRACE_ID_HEADER, traceId);

        // 生成 Span ID：16 位 UUID，标识本次 Feign 调用在分布式链路中的位置
        // 每次 Feign 调用生成新的 SpanId，用于构建调用链路树
        String spanId = UUID.randomUUID().toString().substring(0, 16);
        template.header(SPAN_ID_HEADER, spanId);

        // 记录请求开始时间（毫秒时间戳），响应拦截器可计算调用耗时
        // 通过请求头传递时间戳，实现请求拦截器和响应拦截器之间的数据共享
        template.header(REQUEST_START_TIME, String.valueOf(System.currentTimeMillis()));

        // 标记调用方服务（双写两个头，部分网关/代理会裁剪其中一个）
        // 下游服务可从这两个头中识别请求来源，用于日志记录和监控
        template.header(CALLER_SERVICE, callerServiceName);
        template.header(CALLER_APPLICATION, callerServiceName);

        // 服务间调用携带与网关相同的信任标记，否则下游会拒绝转发来的 userNo。
        if (StringUtils.hasText(gatewayToken)) {
            template.header(GATEWAY_TOKEN_HEADER, gatewayToken);
            template.header(LEGACY_GATEWAY_TOKEN_HEADER, gatewayToken);
        }

        // 登录态随 Feign 往下游走。没有 UserContext（或未引入 instancescale-common）时跳过。
        propagateUserContext(template);

        // 触发统计收集：记录请求开始事件（用于计算总请求数和并发数）
        String serviceName = extractServiceName(template);
        String method = template.method();
        String uri = template.path();

        if (statisticsCollector != null) {
            statisticsCollector.recordRequestStart(serviceName, method, uri);
        }

        if (log.isDebugEnabled()) {
            log.debug("[feign][request] caller={} traceId={} spanId={} service={} method={} uri={}", callerServiceName, traceId, spanId, serviceName, method, uri);
        }
    }

    /**
     * Copy the caller thread's login identity onto the outbound Feign request.
     * UserContext lives in instancescale-common. This module does not depend on it, so the
     * lookup is reflective and a missing class leaves existing trace headers unchanged.
     */
    private void propagateUserContext(RequestTemplate template) {
        if (!UserContextBridge.PRESENT) {
            return;
        }
        try {
            Object ctx = UserContextBridge.GET.invoke(null);
            if (ctx == null) {
                return;
            }
            copyHeader(template, "userNo", UserContextBridge.USER_NO.invoke(ctx), false);
            copyHeader(template, "userNickname", UserContextBridge.NICKNAME.invoke(ctx), true);
            Object tokenId = UserContextBridge.TOKEN_ID.invoke(ctx);
            if (tokenId instanceof String token && StringUtils.hasText(token)
                    && template.headers().get("Authorization") == null) {
                template.header("Authorization", "Bearer " + token.trim());
            }
        } catch (ReflectiveOperationException ex) {
            log.debug("[feign] skip user context propagation: {}", ex.toString());
        }
    }

    private void copyHeader(RequestTemplate template, String name, Object value, boolean encode) {
        if (!(value instanceof String text) || !StringUtils.hasText(text)) {
            return;
        }
        String headerValue = encode ? URLEncoder.encode(text, StandardCharsets.UTF_8) : text;
        template.header(name, headerValue);
    }

    /**
     * Resolves UserContext once. Absent on the classpath means identity is not forwarded.
     */
    private static final class UserContextBridge {
        private static final boolean PRESENT;
        private static final Method GET;
        private static final Method USER_NO;
        private static final Method NICKNAME;
        private static final Method TOKEN_ID;

        static {
            Method get = null;
            Method userNo = null;
            Method nickname = null;
            Method tokenId = null;
            boolean present = false;
            try {
                Class<?> type = Class.forName("com.instancescale.common.context.UserContext");
                get = type.getMethod("get");
                userNo = type.getMethod("getUserNo");
                nickname = type.getMethod("getNickname");
                tokenId = type.getMethod("getTokenId");
                present = true;
            } catch (ClassNotFoundException | NoSuchMethodException ex) {
                present = false;
            }
            PRESENT = present;
            GET = get;
            USER_NO = userNo;
            NICKNAME = nickname;
            TOKEN_ID = tokenId;
        }

        private UserContextBridge() {
        }
    }

    /**
     * 从请求模板中提取目标服务名称
     * 【URL 解析】用于监控指标的 service 标签
     *
     * 解析逻辑：
     * 1. 获取 Feign Target 的 URL（如 http://order-service:8080/api/orders）
     * 2. 去除协议前缀（http:// 或 https://）
     * 3. 截取 host 部分（去掉端口和路径）
     *
     * 示例：
     * - http://order-service:8080/api/orders → order-service
     * - http://user-service/api/users → user-service
     * - 192.168.1.100:8080 → 192.168.1.100
     *
     * 注意：如果使用服务注册中心（如 Nacos/Eureka），
     * 这里的 host 是服务名而非 IP 地址，更便于监控分析
     */
    private String extractServiceName(RequestTemplate template) {
        if (template.feignTarget() != null && template.feignTarget().name() != null
                && !template.feignTarget().name().isBlank()) {
            return template.feignTarget().name();
        }
        String url = template.feignTarget() == null ? null : template.feignTarget().url();
        if (url == null || url.isEmpty()) {
            return "unknown";
        }

        // 去除协议前缀（http:// 或 https://）
        if (url.startsWith("http://") || url.startsWith("https://")) {
            url = url.substring(url.indexOf("://") + 3);
        }

        // 提取 host（去掉端口号和路径）
        int colonIndex = url.indexOf(':');
        int slashIndex = url.indexOf('/');

        if (colonIndex > 0) {
            return url.substring(0, colonIndex);
        }
        if (slashIndex > 0) {
            return url.substring(0, slashIndex);
        }

        return url;
    }
}
