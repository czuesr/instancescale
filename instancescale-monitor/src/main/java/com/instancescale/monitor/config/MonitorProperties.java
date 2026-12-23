package com.instancescale.monitor.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 统一监控配置属性类。
 * <p>
 * 绑定 {@code instancescale.monitor.*} 前缀的配置项，
 * 控制监控功能的开关、指标前缀、各子系统指标的启用状态等。
 * </p>
 *
 * @author InstanceScale
 */
@Data
@ConfigurationProperties(prefix = "instancescale.monitor")
public class MonitorProperties {

    /** 是否启用统一监控 Starter，设为 false 时不注册任何监控相关 Bean */
    private boolean enabled = true;

    /** 自定义指标名前缀（如 instancescale.xxx），所有 Micrometer 指标名都会加上此前缀 */
    private String metricsPrefix = "instancescale";

    /** API 端点配置 */
    private final Api api = new Api();
    /** Prometheus 暴露配置 */
    private final Prometheus prometheus = new Prometheus();
    /** 各子系统指标开关 */
    private final Metrics metrics = new Metrics();
    /** 业务埋点开关 */
    private final Monitoring monitoring = new Monitoring();
    /** 健康探测开关 */
    private final Health health = new Health();
    /** 线程池配置列表 */
    private final List<ThreadPoolConfig> threadPools = new ArrayList<>();

    /**
     * API 端点配置。
     */
    @Data
    public static class Api {
        /** 是否暴露 GET /metrics/json 端点，默认开启，便于业务开发时直接查看指标 */
        private boolean enabled = true;
        /** JSON 指标端点路径 */
        private String path = "/metrics/json";
    }

    /**
     * Prometheus 暴露配置。
     */
    @Data
    public static class Prometheus {
        /** 是否在 management 端点中暴露 prometheus（未配置时由 EnvironmentPostProcessor 补全） */
        private boolean exposureEnabled = true;
    }

    /**
     * 各子系统指标开关，每个开关控制对应 MeterBinder 或 Aspect 是否注册。
     */
    @Data
    public static class Metrics {
        /** JVM 指标（内存、GC、线程、类加载等） */
        private boolean jvm = true;
        /** 进程指标（启动时间、CPU 等） */
        private boolean process = true;
        /** 系统指标（文件描述符等） */
        private boolean system = true;
        /** HikariCP 连接池指标 */
        private boolean hikaricp = true;
        /** HTTP 请求指标 */
        private boolean http = true;
        /** Redis 指标 */
        private boolean redis = true;
        /** Redisson 客户端指标 */
        private boolean redisson = true;
        /** RocketMQ 指标 */
        private boolean rocketmq = true;
        /** 线程池指标 */
        private boolean threadPool = true;
        /** XXL-Job 定时任务指标 */
        private boolean xxlJob = true;
    }

    /**
     * 业务埋点开关（控制 @Monitored 切面和 MonitoringFacade）。
     */
    @Data
    public static class Monitoring {
        /** 是否启用声明式/编程式业务埋点 */
        private boolean enabled = true;
    }

    /**
     * 业务健康探测聚合开关。
     */
    @Data
    public static class Health {
        /** 是否启用 HealthProbe 聚合到 /actuator/health */
        private boolean enabled = true;
    }

    /**
     * 线程池配置定义。
     */
    @Data
    public static class ThreadPoolConfig {
        /** 线程池名称 */
        private String name;
        /** 核心线程数 */
        private int coreSize = 4;
        /** 最大线程数 */
        private int maxSize = 8;
        /** 队列容量 */
        private int queueCapacity = 100;
    }
}
