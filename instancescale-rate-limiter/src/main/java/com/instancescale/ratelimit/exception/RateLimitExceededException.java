package com.instancescale.ratelimit.exception;

/**
 * 限流超限异常。
 * <p>
 * 当请求超过限流阈值时抛出，Web 应用由 {@link com.instancescale.ratelimit.web.RateLimitAdvice}
 * 自动转为 HTTP 429 Too Many Requests 响应。
 * </p>
 *
 * @author InstanceScale
 */
public class RateLimitExceededException extends RuntimeException {

    /** 触发限流的 key */
    private final String key;

    /** 建议重试等待时间（秒） */
    private final long retryAfterSeconds;

    /**
     * 构造函数。
     *
     * @param key               触发限流的 key
     * @param retryAfterSeconds 建议重试等待时间（秒）
     * @param message           自定义错误消息
     */
    public RateLimitExceededException(String key, long retryAfterSeconds, String message) {
        super(message != null ? message : "请求过于频繁，请稍后再试");
        this.key = key;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    /**
     * 获取触发限流的 key。
     *
     * @return 限流键
     */
    public String getKey() {
        return key;
    }

    /**
     * 获取建议重试等待时间（秒）。
     *
     * @return 重试间隔秒数
     */
    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}