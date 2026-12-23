package com.instancescale.feed.core;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

import java.util.concurrent.TimeUnit;

/**
 * Feed 可观测：push/scroll/like/redis.errors。无 MeterRegistry 时为空操作。
 */
public final class FeedMetrics {

    public static final FeedMetrics NOOP = new FeedMetrics(null);

    private final MeterRegistry registry;

    public FeedMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void push(String kind, int fans, boolean ok, long nanos) {
        if (registry == null) {
            return;
        }
        Timer.builder("instancescale.feed.push")
                .tag("kind", kind)
                .tag("outcome", ok ? "ok" : "error")
                .register(registry)
                .record(nanos, TimeUnit.NANOSECONDS);
        if (fans >= 0) {
            registry.summary("instancescale.feed.push.fans", "kind", kind).record(fans);
        }
    }

    public void scroll(int candidates, long nanos) {
        if (registry == null) {
            return;
        }
        Timer.builder("instancescale.feed.scroll").register(registry).record(nanos, TimeUnit.NANOSECONDS);
        registry.summary("instancescale.feed.scroll.candidates").record(candidates);
    }

    public void like(boolean liked) {
        if (registry == null) {
            return;
        }
        Counter.builder("instancescale.feed.like")
                .tag("action", liked ? "like" : "unlike")
                .register(registry)
                .increment();
    }

    public void redisError(String op) {
        if (registry == null) {
            return;
        }
        Counter.builder("instancescale.feed.redis.errors").tag("op", op).register(registry).increment();
    }
}
