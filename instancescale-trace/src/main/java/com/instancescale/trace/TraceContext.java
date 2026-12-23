package com.instancescale.trace;

import org.slf4j.MDC;

import java.security.SecureRandom;
import java.util.Map;

/**
 * 轻量链路上下文工具类。
 * <p>
 * 基于 SLF4J MDC 实现 traceId/spanId 的生成、读写和清理，
 * 不引入 OpenTelemetry/Brave 等外部依赖，零组件即可使用。
 * 后续若升级统一链路平台（SkyWalking/OTel），仅需替换本类的读写实现。
 * </p>
 * <p>
 * 主要职责：
 * <ul>
 *   <li>生成 16 位十六进制 traceId</li>
 *   <li>在当前线程的 MDC 中设置/获取/清除链路上下文</li>
 *   <li>支持跨线程传递 MDC 上下文（通过 {@link #copyContextMap()} 和 {@link #restore(Map)}）</li>
 * </ul>
 * </p>
 *
 * @author InstanceScale
 */
public final class TraceContext {

    /** 透传使用的 HTTP Header 名称（默认 "X-Trace-Id"） */
    public static final String DEFAULT_HEADER_NAME = "X-Trace-Id";

    /** MDC 中 traceId 的键名 */
    public static final String TRACE_KEY = "traceId";

    /** MDC 中 spanId 的键名 */
    public static final String SPAN_KEY = "spanId";

    /** 安全随机数生成器，用于生成 traceId */
    private static final SecureRandom RANDOM = new SecureRandom();

    /** 十六进制字符表 */
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    /** 私有构造函数，防止工具类被实例化 */
    private TraceContext() {
    }

    /**
     * 生成 16 位十六进制 traceId。
     * <p>
     * 使用 {@link SecureRandom} 生成 8 字节随机数，转换为 16 位十六进制字符串。
     * </p>
     *
     * @return 16 位十六进制 traceId 字符串
     */
    /**
     * 上游 traceId 只接受 8 到 64 位字母、数字、点、下划线和连字符，避免日志注入和超长头。
     */
    public static boolean isAcceptable(String traceId) {
        if (traceId == null) {
            return false;
        }
        String value = traceId.trim();
        int length = value.length();
        if (length < 8 || length > 64) {
            return false;
        }
        for (int i = 0; i < length; i++) {
            char ch = value.charAt(i);
            boolean ok = (ch >= 'a' && ch <= 'z')
                    || (ch >= 'A' && ch <= 'Z')
                    || (ch >= '0' && ch <= '9')
                    || ch == '.' || ch == '_' || ch == '-';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    public static String generateId() {
        byte[] bytes = new byte[8];
        RANDOM.nextBytes(bytes);
        StringBuilder sb = new StringBuilder(16);
        for (byte b : bytes) {
            sb.append(HEX[(b >> 4) & 0xF]).append(HEX[b & 0xF]);
        }
        return sb.toString();
    }

    /**
     * 获取当前线程的 traceId。
     *
     * @return traceId，未设置时返回 null
     */
    public static String currentTraceId() {
        return MDC.get(TRACE_KEY);
    }

    /**
     * 获取当前线程的 spanId。
     *
     * @return spanId，未设置时返回 null
     */
    public static String currentSpanId() {
        return MDC.get(SPAN_KEY);
    }

    /**
     * 设置当前线程的链路上下文。
     * <p>
     * 一般由入口过滤器（{@link TraceContextFilter}）在请求处理前调用。
     * 仅在参数非 null 且非空时才写入 MDC。
     * </p>
     *
     * @param traceId 链路追踪 ID
     * @param spanId  跨度 ID
     */
    public static void setCurrent(String traceId, String spanId) {
        if (traceId != null && !traceId.isBlank()) {
            MDC.put(TRACE_KEY, traceId);
        }
        if (spanId != null && !spanId.isBlank()) {
            MDC.put(SPAN_KEY, spanId);
        }
    }

    /**
     * 清除当前线程的链路上下文（traceId 和 spanId）。
     * <p>
     * 一般在请求处理完毕后由过滤器的 finally 块调用。
     * 仅移除框架管理的键，不影响业务自定义的 MDC 键。
     * </p>
     */
    public static void clear() {
        MDC.remove(TRACE_KEY);
        MDC.remove(SPAN_KEY);
    }

    /**
     * 拷贝当前线程的完整 MDC 上下文（含 traceId/spanId 及业务自定义键）。
     * <p>
     * 供异步线程恢复使用，配合 {@link MdcTraceTaskDecorator} 实现跨线程传递。
     * </p>
     *
     * @return MDC 上下文的副本；当前线程无 MDC 时返回空 Map
     */
    public static Map<String, String> copyContextMap() {
        Map<String, String> map = MDC.getCopyOfContextMap();
        return map != null ? map : java.util.Collections.emptyMap();
    }

    /**
     * 恢复指定的 MDC 上下文到当前线程。
     * <p>
     * 空 Map / null：清除当前 MDC，避免线程池复用时残留上一次请求的 trace。
     * </p>
     *
     * @param previous 需要恢复的 MDC 上下文 Map
     */
    public static void restore(Map<String, String> previous) {
        if (previous == null || previous.isEmpty()) {
            MDC.clear();
            return;
        }
        MDC.setContextMap(previous);
    }
}
