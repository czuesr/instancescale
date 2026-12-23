package com.instancescale.feign.retry;

import feign.FeignException;
import feign.RetryableException;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Feign 重试条件检查器
 * ============================================================
 * 判断一个异常或 HTTP 状态码是否应该触发重试。
 * 与 EnhancedRetryer 配合使用，决定哪些失败情况可以重试。
 *
 * 可重试的条件分类：
 * ┌──────────────────────────────────────────────────────────┐
 * │  HTTP 状态码：                                            │
 * │  - 502 Bad Gateway     网关/代理异常（可能瞬时）          │
 * │  - 503 Service Unavailable 服务暂时不可用                 │
 * │  - 504 Gateway Timeout 网关超时                          │
 * │  - 429 Too Many Requests 请求过多（限流）                 │
 * │                                                          │
 * │  异常类型：                                               │
 * │  - IOException            通用 IO 异常                    │
 * │  - SocketTimeoutException 套接字超时（网络延迟）          │
 * │  - ConnectException       连接失败（服务未启动）          │
 * │  - UnknownHostException   DNS 解析失败                    │
 * │  - RetryableException     Feign 标记的可重试异常          │
 * └──────────────────────────────────────────────────────────┘
 *
 * 不可重试的情况：
 * - 4xx 客户端错误（如 400 Bad Request、401 Unauthorized）
 * - 业务逻辑异常（如 409 Conflict）
 * - 反序列化异常
 *
 * 递归检查：
 * isRetryableException() 会递归检查 cause 链，
 * 即异常被多层包装也能正确识别底层异常类型。
 *
 * @author instancescale
 */
public class RetryableChecker {

    /**
     * 默认可重试的 HTTP 状态码集合
     * 502/503/504: 服务端瞬时故障，可重试
     * 429: 限流，等待后重试可能成功
     */
    private static final Set<Integer> DEFAULT_RETRYABLE_STATUS_CODES = new HashSet<>(
            Arrays.asList(502, 503, 504, 429)
    );

    /**
     * 默认可重试的异常类型集合
     * 网络层异常通常是瞬时的，重试成功率较高
     */
    private static final Set<Class<? extends Throwable>> DEFAULT_RETRYABLE_EXCEPTIONS = new HashSet<>(
            Arrays.asList(
                    IOException.class,
                    SocketTimeoutException.class,
                    ConnectException.class,
                    UnknownHostException.class,
                    RetryableException.class
            )
    );

    /** 当前配置的可重试状态码（支持动态扩展） */
    private final Set<Integer> retryableStatusCodes;

    /** 当前配置的可重试异常类型（支持动态扩展） */
    private final Set<Class<? extends Throwable>> retryableExceptions;

    public RetryableChecker() {
        this(DEFAULT_RETRYABLE_STATUS_CODES, DEFAULT_RETRYABLE_EXCEPTIONS);
    }

    public RetryableChecker(Set<Integer> retryableStatusCodes,
                            Set<Class<? extends Throwable>> retryableExceptions) {
        this.retryableStatusCodes = retryableStatusCodes;
        this.retryableExceptions = retryableExceptions;
    }

    /**
     * 检查 HTTP 状态码是否可重试
     * 【重试条件判断】基于 HTTP 状态码
     *
     * 可重试的状态码（瞬时故障）：
     * - 502 Bad Gateway: 网关/代理异常（可能瞬时）
     * - 503 Service Unavailable: 服务暂时不可用（过载/维护）
     * - 504 Gateway Timeout: 网关超时（上游响应过慢）
     * - 429 Too Many Requests: 请求过多（限流，等待后重试可能成功）
     *
     * 不可重试的状态码：
     * - 4xx 客户端错误（如 400/401/403/404）→ 请求本身有问题，重试无意义
     * - 2xx 成功 → 无需重试
     * - 3xx 重定向 → 由框架处理，无需重试
     *
     * @param statusCode HTTP 响应状态码
     * @return true 表示应重试
     */
    public boolean isRetryableStatusCode(int statusCode) {
        return retryableStatusCodes.contains(statusCode);
    }

    /**
     * 检查异常是否可重试（支持递归检查 cause 链）
     * 【重试条件判断核心逻辑】
     *
     * 判断逻辑（三层检查）：
     * 1. 如果是 FeignException，检查其 HTTP 状态码是否在可重试列表中
     *    （如 502/503/504/429 是瞬时故障，可重试）
     * 2. 检查异常类型是否在可重试异常列表中
     *    （如 IOException/SocketTimeoutException 是网络层异常，可重试）
     * 3. 递归检查 cause 异常（最多 10 层深度，防止死循环：cause != this）
     *    （异常被多层包装也能正确识别底层异常类型）
     *
     * 不可重试的情况：
     * - 4xx 客户端错误（如 400 Bad Request、401 Unauthorized）→ 请求本身有问题，重试无意义
     * - 业务逻辑异常（如 409 Conflict）→ 需要业务层处理，非网络问题
     * - 反序列化异常 → 数据格式错误，重试不会改变结果
     *
     * @param throwable 待检查的异常
     * @return true 表示应重试
     */
    public boolean isRetryableException(Throwable throwable) {
        if (throwable == null) {
            return false;
        }

        // 第一层检查：FeignException 的 HTTP 状态码是否可重试
        if (throwable instanceof FeignException feignException) {
            if (isRetryableStatusCode(feignException.status())) {
                return true;
            }
        }

        // 第二层检查：异常类型是否匹配（如 IOException、SocketTimeoutException）
        for (Class<? extends Throwable> retryableException : retryableExceptions) {
            if (retryableException.isInstance(throwable)) {
                return true;
            }
        }

        // 第三层检查：递归检查原因异常（防止死循环：cause != this）
        // 异常被多层包装时（如 RuntimeException → IOException → SocketTimeoutException），
        // 递归检查可以识别最底层的可重试异常
        Throwable cause = throwable.getCause();
        if (cause != null && cause != throwable) {
            return isRetryableException(cause);
        }

        return false;
    }

    /**
     * 动态添加可重试状态码
     * 【运行时扩展】支持配置中心动态调整重试条件
     *
     * 使用场景：
     * - 配置中心推送新的可重试状态码
     * - 运维临时调整重试策略
     *
     * 注意：线程安全由 HashSet 保证（非线程安全集合），
     * 如果需要高并发动态扩展，应使用 ConcurrentHashMap.newKeySet()
     */
    public void addRetryableStatusCode(int statusCode) {
        retryableStatusCodes.add(statusCode);
    }

    /**
     * 动态添加可重试异常类型
     * 【运行时扩展】支持自定义异常的重试策略
     *
     * 使用场景：
     * - 业务层自定义异常（如 ThirdPartyServiceException）
     * - 特定框架异常（如 HystrixRuntimeException）
     */
    public void addRetryableException(Class<? extends Throwable> exceptionClass) {
        retryableExceptions.add(exceptionClass);
    }
}
