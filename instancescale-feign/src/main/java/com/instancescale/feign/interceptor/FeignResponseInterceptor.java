package com.instancescale.feign.interceptor;

import com.instancescale.feign.statistics.FeignStatisticsCollector;
import feign.InvocationContext;
import feign.Response;
import feign.ResponseInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Feign 响应拦截器（ResponseInterceptor）
 * ============================================================
 * 在 Feign 调用返回响应后执行，负责：
 * 1. 计算调用耗时（通过记录开始和结束时间差）
 * 2. 区分成功/失败并上报统计指标
 * 3. 输出调试日志（包含调用方、服务名、HTTP 方法、状态码、耗时）
 *
 * 在 Feign 调用链中的位置：
 * ┌──────────────────────────────────────────────────────────┐
 * │  RequestInterceptor.apply()     → 请求前处理              │
 * │  Client.execute()               → 发送 HTTP 请求         │
 * │  ResponseInterceptor.intercept() → 本类在此介入（响应后） │
 * └──────────────────────────────────────────────────────────┘
 *
 * 与 FeignRequestInterceptor 的配合：
 * - RequestInterceptor: 添加 X-Request-Start-Time 头
 * - ResponseInterceptor: 计算耗时并上报指标
 * - 两者通过 FeignStatisticsCollector 共享统计数据
 *
 * 指标收集：
 * - 成功：recordSuccess(service, method, uri, duration)
 * - 失败：recordFailure(service, method, uri, duration, error)
 * - 包含 HTTP 状态码、URI、异常类型等维度信息
 *
 * @author instancescale
 */
public class FeignResponseInterceptor implements ResponseInterceptor {

    private static final Logger log = LoggerFactory.getLogger(FeignResponseInterceptor.class);

    /** 统计收集器，用于记录调用成功/失败指标 */
    private final FeignStatisticsCollector statisticsCollector;

    /** 调用方服务名称，用于日志标识 */
    private final String callerServiceName;

    public FeignResponseInterceptor(FeignStatisticsCollector statisticsCollector) {
        this(statisticsCollector, "unknown");
    }

    public FeignResponseInterceptor(FeignStatisticsCollector statisticsCollector, String callerServiceName) {
        this.statisticsCollector = statisticsCollector;
        this.callerServiceName = callerServiceName != null ? callerServiceName : "unknown";
    }

    /**
     * 拦截 Feign 响应，记录调用指标
     *
     * @param invocationContext 调用上下文（包含 Response 信息）
     * @param chain             调用链（调用 chain.next() 执行后续逻辑）
     * @return 调用结果
     * @throws Exception 调用失败时抛出异常
     */
    /**
     * 拦截 Feign 响应，记录调用指标
     * 【Feign 响应后处理】在实际 HTTP 请求完成后执行
     *
     * 执行流程：
     * 1. 记录开始时间
     * 2. 执行后续调用链（chain.next() 执行实际 HTTP 请求）
     * 3. 计算耗时 = 结束时间 - 开始时间
     * 4. 根据成功/失败调用统计收集器的对应方法
     * 5. 上报到 Micrometer 指标体系（Prometheus/Grafana 可视化）
     *
     * 注意：即使统计记录失败，也不会影响正常调用流程
     */
    @Override
    public Object intercept(InvocationContext invocationContext, Chain chain) throws Exception {
        long startTime = System.currentTimeMillis();
        try {
            // 执行后续调用链（实际的 HTTP 请求在这里发生）
            Object result = chain.next(invocationContext);
            long duration = System.currentTimeMillis() - startTime;
            // 记录成功指标：耗时、服务名、HTTP 方法、URI
            recordMetrics(invocationContext, duration, true, null);
            return result;
        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            // 记录失败指标：耗时、异常类型
            recordMetrics(invocationContext, duration, false, e);
            throw e;
        }
    }

    /**
     * 记录调用指标
     * 提取 Response 中的 HTTP 状态码、URI、HTTP 方法等信息，
     * 根据成功/失败调用统计收集器的对应方法。
     *
     * 注意：即使统计记录失败，也不会影响正常调用流程。
     */
    /**
     * 记录调用指标
     * 【指标收集核心逻辑】
     *
     * 流程：
     * 1. 从 Response 中提取 HTTP 状态码、URI、HTTP 方法等信息
     * 2. 根据成功/失败调用统计收集器的对应方法
     * 3. 上报到 Micrometer 指标体系（Prometheus/Grafana 可视化）
     *
     * 注意：即使统计记录失败，也不会影响正常调用流程
     */
    private void recordMetrics(InvocationContext context, long duration, boolean success, Exception error) {
        try {
            String methodName = "unknown";
            String serviceName = "unknown";
            String uri = "unknown";
            Integer status = null;
            try {
                // 从调用上下文获取响应信息（可能为 null，需要防御性编程）
                Response response = context.response();
                if (response != null) {
                    status = response.status();
                    if (response.request() != null) {
                        uri = response.request().url();
                        methodName = response.request().httpMethod().name();
                        serviceName = resolveServiceName(response, uri);
                    }
                }
            } catch (Exception ignored) {
                // 响应信息提取失败时使用默认值（不影响统计记录）
            }

            if (success) {
                // 记录成功指标：耗时、服务名、HTTP 方法、URI
                if (statisticsCollector != null) {
                    statisticsCollector.recordSuccess(serviceName, methodName, uri, duration);
                }
                if (log.isDebugEnabled()) {
                    log.debug("[feign][response] 成功 | caller={} service={} method={} status={} duration={}ms uri={}",
                            callerServiceName, serviceName, methodName, status, duration, uri);
                }
            } else {
                // 记录失败指标：耗时、异常类型
                if (statisticsCollector != null) {
                    statisticsCollector.recordFailure(serviceName, methodName, uri, duration, error);
                } else {
                    log.warn("[feign][response] 失败 | caller={} service={} method={} status={} duration={}ms uri={} error={}",
                            callerServiceName, serviceName, methodName, status, duration, uri,
                            error != null ? error.getMessage() : "unknown");
                }
            }
        } catch (Exception e) {
            // 统计记录失败时仅输出警告日志，不影响正常调用流程
            log.warn("[feign][response] 记录统计失败: {}", e.getMessage());
        }
    }

    /**
     * 从 URL 中提取目标服务名称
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
     */
    private String resolveServiceName(Response response, String url) {
        try {
            if (response.request() != null
                    && response.request().requestTemplate() != null
                    && response.request().requestTemplate().feignTarget() != null
                    && response.request().requestTemplate().feignTarget().name() != null
                    && !response.request().requestTemplate().feignTarget().name().isBlank()) {
                return response.request().requestTemplate().feignTarget().name();
            }
        } catch (Exception ignored) {
            // 旧版本 Feign Request 可能没有 requestTemplate，回退到 URL host
        }
        return extractServiceName(url);
    }

    private String extractServiceName(String url) {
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
