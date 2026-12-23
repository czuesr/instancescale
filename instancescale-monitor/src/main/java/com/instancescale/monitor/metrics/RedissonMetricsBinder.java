package com.instancescale.monitor.metrics;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.redisson.api.RedissonClient;

/**
 * Redisson 客户端健康指标绑定器。
 * <p>
 * 注册一个 Gauge 指标，指示 Redisson 客户端是否可用（1=可用，0=已关闭）。
 * </p>
 *
 * @author InstanceScale
 */
public class RedissonMetricsBinder implements MeterBinder {

    /** Redisson 客户端实例 */
    private final RedissonClient redissonClient;
    /** 指标名前缀 */
    private final String prefix;

    /**
     * 构造函数。
     *
     * @param redissonClient Redisson 客户端实例
     * @param prefix         指标名前缀
     */
    public RedissonMetricsBinder(RedissonClient redissonClient, String prefix) {
        this.redissonClient = redissonClient;
        this.prefix = prefix;
    }

    /**
     * 绑定 Redisson 可用性指标到 Micrometer 注册中心。
     *
     * @param registry Micrometer 指标注册中心
     */
    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder(prefix + ".redisson.available", redissonClient, client -> client.isShutdown() ? 0 : 1)
                .description("Redisson client available (1=yes)")
                .register(registry);
    }
}
