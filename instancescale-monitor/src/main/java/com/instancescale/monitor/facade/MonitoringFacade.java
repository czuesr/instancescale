package com.instancescale.monitor.facade;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.Timer;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Supplier;

/**
 * 编程式监控门面：面向业务代码的指标快速入口。
 * <p>
 * 与自研内存指标桶（MetricsCollector）定位相同、调用形态兼容，但底层直接写入
 * Micrometer {@link MeterRegistry}，默认带上公共标签并走 Prometheus 采集链路：
 * 指标可抓取、可趋势、可告警、可重启后由 Prometheus 侧保留历史。
 * <p>
 * 典型用法（与旧 MetricsCollector 一一对应）：
 * <pre>
 * monitoring.record("rag.upload", costMs);                          // 原 MetricsCollector.record
 * monitoring.increment("redis.miss");                               // 原 incrementCounter
 * monitoring.increment("api.calls", "status", "500");               // 原 incrementCounter(tags)
 * </pre>
 */
public class MonitoringFacade {

    private final MeterRegistry registry;
    private final String prefix;
    private final ConcurrentMap<String, Timer> timers = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Counter> counters = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, DistributionSummary> summaries = new ConcurrentHashMap<>();

    public MonitoringFacade(MeterRegistry registry, String prefix) {
        this.registry = registry;
        this.prefix = prefix;
    }

    /**
     * 记录一次耗时（毫秒）。同名指标自动聚合为 Timer（秒单位，含百分位直方图）。
     */
    public void record(String name, long durationMs, String... tagKeyValues) {
        timer(name, tagKeyValues).record(Duration.ofMillis(durationMs));
    }

    /**
     * 自增计数。
     */
    public void increment(String name, String... tagKeyValues) {
        counter(name, tagKeyValues).increment();
    }

    /**
     * 记录分布（字节数、粉丝数、批大小等）。
     */
    public void recordDistribution(String name, double amount, String... tagKeyValues) {
        summary(name, tagKeyValues).record(amount);
    }

    /**
     * 自增指定数量。
     */
    public void incrementBy(String name, long amount, String... tagKeyValues) {
        counter(name, tagKeyValues).increment(amount);
    }

    /**
     * 注册一个可由外部值源驱动的 Gauge（如连接池活跃数、队列长度）。
     *
     * @param name         指标名
     * @param supplier     值提供者，返回当前 Gauge 值
     * @param tagKeyValues 标签键值对（交替排列）
     */
    public void gauge(String name, Supplier<Number> supplier, String... tagKeyValues) {
        Gauge.builder(prefix + "." + name, supplier)
                .tags(parseTags(tagKeyValues))
                .register(registry);
    }

    /**
     * 手工采样：开始计时。
     *
     * @return {@link Timer.Sample} 实例，配合 {@link #stop} 使用
     */
    public Timer.Sample start() {
        return Timer.start(registry);
    }

    /**
     * 结束一次手工采样并记录到 Timer。
     *
     * @param sample      由 {@link #start()} 返回的采样实例
     * @param name        指标名
     * @param tagKeyValues 标签键值对（交替排列）
     */
    public void stop(Timer.Sample sample, String name, String... tagKeyValues) {
        sample.stop(timer(name, tagKeyValues));
    }

    /**
     * 导出当前指标快照（兼容旧 MetricsCollector#getReport 的数据形态）。
     *
     * @return 包含时间戳和所有指标数据的 Map
     */
    public Map<String, Object> report() {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("timestamp", System.currentTimeMillis());
        Map<String, Object> metrics = new LinkedHashMap<>();
        registry.getMeters().forEach(meter -> {
            String name = meter.getId().getName();
            if (!name.startsWith(prefix + ".")) {
                return;
            }
            Map<String, Object> snapshot = new LinkedHashMap<>();
            if (meter instanceof Timer timer) {
                long count = timer.count();
                java.util.concurrent.TimeUnit baseUnit = timer.baseTimeUnit();
                snapshot.put("count", count);
                snapshot.put("totalMs", Duration.ofNanos((long) timer.totalTime(baseUnit)).toMillis());
                snapshot.put("maxMs", Duration.ofNanos((long) timer.max(baseUnit)).toMillis());
                snapshot.put("avgMs", count > 0 ? Duration.ofNanos((long) (timer.totalTime(baseUnit) / count)).toMillis() : 0);
            } else if (meter instanceof Counter counter) {
                snapshot.put("count", (long) counter.count());
            }
            if (!snapshot.isEmpty()) {
                metrics.put(displayName(name), snapshot);
            }
        });
        report.put("metricsCount", metrics.size());
        report.put("metrics", metrics);
        return report;
    }

    /**
     * 获取或创建 Timer 实例（带百分位直方图）。
     *
     * @param name         指标名
     * @param tagKeyValues 标签键值对
     * @return Timer 实例
     */
    private Timer timer(String name, String... tagKeyValues) {
        return timers.computeIfAbsent(key(name, tagKeyValues),
                k -> Timer.builder(prefix + "." + name)
                        .tags(parseTags(tagKeyValues))
                        .publishPercentileHistogram()
                        .register(registry));
    }

    /**
     * 获取或创建 Counter 实例。
     *
     * @param name         指标名
     * @param tagKeyValues 标签键值对
     * @return Counter 实例
     */
    private Counter counter(String name, String... tagKeyValues) {
        return counters.computeIfAbsent(key(name, tagKeyValues),
                k -> Counter.builder(prefix + "." + name)
                        .tags(parseTags(tagKeyValues))
                        .register(registry));
    }

    private DistributionSummary summary(String name, String... tagKeyValues) {
        return summaries.computeIfAbsent(key(name, tagKeyValues),
                k -> DistributionSummary.builder(prefix + "." + name)
                        .tags(parseTags(tagKeyValues))
                        .publishPercentileHistogram()
                        .register(registry));
    }

    /**
     * 生成指标缓存键（指标名 + 标签键值拼接）。
     *
     * @param name         指标名
     * @param tagKeyValues 标签键值对
     * @return 唯一键字符串
     */
    private static String key(String name, String... tagKeyValues) {
        return name + "|" + String.join("|", tagKeyValues);
    }

    /**
     * 解析标签键值对数组为 {@link Tag} 列表。
     *
     * @param tagKeyValues 交替排列的标签键和值
     * @return Tag 列表
     */
    private List<Tag> parseTags(String... tagKeyValues) {
        List<Tag> tags = new ArrayList<>();
        if (tagKeyValues == null) {
            return tags;
        }
        for (int i = 0; i + 1 < tagKeyValues.length; i += 2) {
            tags.add(Tag.of(tagKeyValues[i], tagKeyValues[i + 1]));
        }
        return tags;
    }

    /**
     * 去除指标全名中的前缀，生成显示名。
     *
     * @param fullName 指标全名（含前缀）
     * @return 去除前缀后的显示名
     */
    private String displayName(String fullName) {
        return fullName.startsWith(prefix + ".") ? fullName.substring(prefix.length() + 1) : fullName;
    }
}