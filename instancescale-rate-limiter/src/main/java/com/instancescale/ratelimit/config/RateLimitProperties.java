package com.instancescale.ratelimit.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 限流配置：{@code instancescale.ratelimit.*}。
 * <p>
 * Redis 默认算法为滑动窗口（{@link Algorithm#SLIDING}）；固定窗口仅兼容旧部署。
 * </p>
 */
@ConfigurationProperties(prefix = "instancescale.ratelimit")
public class RateLimitProperties {

    private boolean enabled = true;
    private LimitMode mode = LimitMode.REDIS;
    /** Redis 算法；MEMORY 模式始终为进程内滑动窗口 */
    private Algorithm algorithm = Algorithm.SLIDING;
    /** Redis 异常时是否 fail-open（放行）。默认 false，避免限流失效后把下游打满。 */
    private boolean failOpen = false;

    public enum LimitMode {
        MEMORY,
        REDIS
    }

    public enum Algorithm {
        /** 固定窗口 INCR+EXPIRE */
        FIXED,
        /** 滑动窗口 ZSET */
        SLIDING
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public LimitMode getMode() {
        return mode;
    }

    public void setMode(LimitMode mode) {
        this.mode = mode;
    }

    public void setMode(String mode) {
        this.mode = LimitMode.valueOf(mode.toUpperCase());
    }

    public Algorithm getAlgorithm() {
        return algorithm;
    }

    public void setAlgorithm(Algorithm algorithm) {
        this.algorithm = algorithm;
    }

    public void setAlgorithm(String algorithm) {
        this.algorithm = Algorithm.valueOf(algorithm.toUpperCase());
    }

    public boolean isFailOpen() {
        return failOpen;
    }

    public void setFailOpen(boolean failOpen) {
        this.failOpen = failOpen;
    }
}
