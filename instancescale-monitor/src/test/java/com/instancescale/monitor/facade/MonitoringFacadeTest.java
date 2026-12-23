package com.instancescale.monitor.facade;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class MonitoringFacadeTest {

    private MeterRegistry registry;
    private MonitoringFacade facade;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        facade = new MonitoringFacade(registry, "instancescale");
    }

    @Test
    void record_accumulatesTimer() {
        facade.record("rag.upload", 100);
        facade.record("rag.upload", 200);

        Timer timer = registry.find("instancescale.rag.upload").timer();
        assertThat(timer).isNotNull();
        assertThat(timer.count()).isEqualTo(2);
    }

    @Test
    void increment_countsPerTagCombination() {
        facade.increment("redis.miss");
        facade.increment("redis.miss");
        facade.increment("api.calls", "status", "500");

        assertThat(registry.find("instancescale.redis.miss").counter().count()).isEqualTo(2);
        assertThat(registry.find("instancescale.api.calls").tag("status", "500").counter().count()).isEqualTo(1);
    }

    @Test
    void gauge_registersSupplierDrivenValue() {
        AtomicLong source = new AtomicLong(3);
        facade.gauge("queue.size", source::get);

        Gauge gauge = registry.find("instancescale.queue.size").gauge();
        assertThat(gauge).isNotNull();
        assertThat(gauge.value()).isEqualTo(3.0);
        source.set(8);
        assertThat(gauge.value()).isEqualTo(8.0);
    }

    @Test
    void startStop_recordsManualSample() {
        Timer.Sample sample = facade.start();
        facade.stop(sample, "agent.list");

        Timer timer = registry.find("instancescale.agent.list").timer();
        assertThat(timer).isNotNull();
        assertThat(timer.count()).isEqualTo(1);
    }

    @Test
    void report_exportsTimersAndCountersWithPrefixFilter() {
        facade.record("chat.stream", 300);
        facade.increment("redis.miss");

        Map<String, Object> report = facade.report();

        assertThat(report).containsKey("metricsCount");
        @SuppressWarnings("unchecked")
        Map<String, Object> metrics = (Map<String, Object>) report.get("metrics");
        assertThat(metrics).containsKeys("chat.stream", "redis.miss");
        @SuppressWarnings("unchecked")
        Map<String, Object> chatSnapshot = (Map<String, Object>) metrics.get("chat.stream");
        assertThat(chatSnapshot).containsKeys("count", "totalMs", "maxMs");
        @SuppressWarnings("unchecked")
        Map<String, Object> redisSnapshot = (Map<String, Object>) metrics.get("redis.miss");
        assertThat(((Number) redisSnapshot.get("count")).longValue()).isEqualTo(1);
    }

    @Test
    void report_ignoresNonPrefixedMetrics() {
        Counter.builder("unrelated.metric").register(registry).increment();
        facade.increment("mine");

        Map<String, Object> report = facade.report();
        @SuppressWarnings("unchecked")
        Map<String, Object> metrics = (Map<String, Object>) report.get("metrics");
        assertThat(metrics).containsKey("mine");
        assertThat(metrics).doesNotContainKey("unrelated.metric");
    }
}