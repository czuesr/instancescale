# instancescale-monitor

统一监控 Starter，基于 Micrometer + Prometheus 为 Spring Boot 应用提供开箱即用的可观测性能力。

## 特性

- **零配置开箱即用** — 引入依赖即自动采集 10 大类 30+ 指标
- **自动补绑** — 应用启动后检查缺失指标并自动补绑，避免面板无数据
- **条件装配** — 按 classpath 自动启用 Redisson / RocketMQ / XXL-Job 等指标
- **公共标签** — 自动为所有指标添加 `application`（服务名）和 `framework`（框架来源）标签
- **自动暴露 Prometheus 端点** — 未配置 exposure.include 时默认补上 Prometheus；显式配置时保持原样
- **JSON API** — 默认暴露 `/metrics/json`，仅本机可访问；`/actuator/prometheus` 默认本机和内网可抓取
- **业务埋点** — `@Monitored` 与 `MonitoringFacade`

## 整体架构

```
┌─────────────────────────────────────────────────────────┐
│                     你的 Spring Boot 应用                │
│  ┌────────────┐  ┌────────────┐  ┌──────────────┐      │
│  │ HikariCP   │  │ Redisson   │  │ Kafka/Rabbit │      │
│  │ Micrometer │  │ Micrometer │  │ Micrometer   │      │
│  └─────┬──────┘  └─────┬──────┘  └──────┬───────┘      │
│        │               │                 │              │
│        └───────────────┼─────────────────┘              │
│                        ▼                                │
│              ┌──────────────────┐                       │
│              │ MeterRegistry    │                       │
│              │ (PrometheusMeter │                       │
│              │  Registry)       │                       │
│              └────────┬─────────┘                       │
│                       │                                 │
│  Actuator  ◄──────────┼──────────► REST API            │
│  /actuator/prometheus │                                 │
└───────────────────────┼─────────────────────────────────┘
                        │
                        ▼
              ┌─────────────────┐
              │   Prometheus     │
              │   (拉取指标)      │
              └────────┬────────┘
                       │
                       ▼
              ┌─────────────────┐
              │     Grafana      │
              │   (可视化面板)    │
              └─────────────────┘
```

---

业务接入与本地看板见仓库根目录 [MONITORING.md](../MONITORING.md)。方法上加 `@Monitored("order.create")`，或注入 `MonitoringFacade` 调用 `increment` / `record`。

## 快速开始

### 1. 引入依赖

```xml
<dependency>
    <groupId>io.instancescale</groupId>
    <artifactId>instancescale-monitor</artifactId>
    <version>1.0-SNAPSHOT</version>
</dependency>
```

### 2. 零配置启动

```yaml
# 什么都不用写，所有功能默认启用
```

### 3. 验证

```bash
# Prometheus 格式
curl http://localhost:8080/actuator/prometheus | head -20

# 自定义指标
curl http://localhost:8080/actuator/prometheus | grep "instancescale"

# JSON 格式（默认开启）
curl http://localhost:8080/metrics/json
```

### 4. 配置 Prometheus 抓取

```yaml
# prometheus.yml
scrape_configs:
  - job_name: 'instancescale-spring-boot'
    metrics_path: '/actuator/prometheus'
    static_configs:
      - targets: ['your-app-host:8080']
```

## 配置项

```yaml
instancescale:
  monitor:
    # 全局开关（默认 true）
    enabled: true

    # 指标前缀（默认 "instancescale"）
    metrics-prefix: instancescale

    # 指标分类开关（默认都 true）
    metrics:
      jvm: true           # JVM 内存/GC/线程
      process: true       # 进程 CPU/启动时间
      system: true        # 系统级指标
      hikaricp: true      # HikariCP 连接池
      http: true          # HTTP 请求指标
      redis: true         # Redis 指标
      redisson: true      # Redisson 连接状态
      rocketmq: true      # RocketMQ 统计
      thread-pool: true   # 线程池监控
      xxl-job: true       # XXL-Job 执行监控

    # JSON API 配置（默认开启）
    api:
      enabled: true
      path: /metrics/json
```

## 监控指标

### 1. JVM 内存（6 指标）
| 指标 | 说明 |
|------|------|
| `jvm_memory_used_bytes` | 堆/非堆内存使用量 |
| `jvm_memory_max_bytes` | 堆/非堆最大内存 |
| `jvm_memory_committed_bytes` | 已提交内存 |
| `jvm_buffer_total_capacity_bytes` | Buffer 总容量 |

### 2. JVM GC（5 指标）
| 指标 | 说明 |
|------|------|
| `jvm_gc_pause_seconds_count` | GC 次数 |
| `jvm_gc_pause_seconds_sum` | GC 总耗时 |
| `jvm_gc_max_overhead_percent` | GC 最大开销 |
| `jvm_gc_live_data_size_bytes` | 存活数据大小 |
| `jvm_gc_memory_promoted_bytes_total` | 晋升内存大小 |

### 3. JVM 线程（2 指标）
| 指标 | 说明 |
|------|------|
| `jvm_threads_live_threads` | 存活线程数 |
| `jvm_threads_blocked_threads` | BLOCKED 线程数 |

### 4. 进程/CPU（3 指标）
| 指标 | 说明 |
|------|------|
| `process_cpu_usage` | 进程 CPU 使用率 |
| `system_cpu_usage` | 系统 CPU 使用率 |
| `process_uptime_seconds` | 进程启动时间 |

### 5. HikariCP 连接池（5 指标）
| 指标 | 说明 |
|------|------|
| `hikaricp_connections_active` | 活跃连接数 |
| `hikaricp_connections_idle` | 空闲连接数 |
| `hikaricp_connections_pending` | 等待线程数 |
| `hikaricp_connections_max` | 最大连接数 |
| `hikaricp_connection_timeout_total` | 超时总数 |

### 6. Redisson（1 指标）
| 指标 | 说明 |
|------|------|
| `{prefix}.redisson.available` | 连接状态（1=可用，0=不可用） |

### 7. RocketMQ（2 指标）
| 指标 | 说明 |
|------|------|
| `{prefix}.rocketmq.template.beans` | RocketMQTemplate 数量 |
| `{prefix}.rocketmq.listener.beans` | 消费者容器数量 |

### 8. 线程池（动态指标）
| 指标 | 说明 |
|------|------|
| `{prefix}.threadpool.{name}.pool_size` | 线程池大小 |
| `{prefix}.threadpool.{name}.active_count` | 活跃线程数 |
| `{prefix}.threadpool.{name}.queue_size` | 队列大小 |
| `{prefix}.threadpool.{name}.completed_tasks` | 完成任务数 |

自动监控所有 `ThreadPoolTaskExecutor`、`ThreadPoolExecutor`、`ExecutorService` Bean。

### 9. XXL-Job（2 指标）
| 指标 | 说明 |
|------|------|
| `{prefix}.xxljob.executions` | 执行次数（按 job/status 标签） |
| `{prefix}.xxljob.duration` | 执行耗时（按 job/status 标签） |

通过 AOP `@Around("@annotation(xxlJob)")` 自动拦截。

### 10. HTTP 请求（4+ 指标）
| 指标 | 说明 |
|------|------|
| `http_server_requests_seconds_count` | 请求次数 |
| `http_server_requests_seconds_sum` | 响应总耗时 |
| `http_server_requests_seconds_max` | 最大响应时间 |
| `http_server_requests_active_seconds_count` | 活跃请求数 |

## 架构

```
┌────────────────────────────────────────────────────────────┐
│                    instancescale-monitor                         │
│                                                            │
│  ┌─────────────────────────────────────────────────────┐  │
│  │              数据采集层（自动绑定）                    │  │
│  │  JVM 内存/GC/线程   (Micrometer 自动)               │  │
│  │  进程 CPU/启动时间  (Micrometer 自动)               │  │
│  │  HikariCP 连接池    (ApplicationReady 补绑)         │  │
│  │  Redisson 连接状态  (Gauge 手动绑定)                │  │
│  │  RocketMQ 统计      (Gauge 反射统计)               │  │
│  │  线程池监控          (BeanPostProcessor 自动)       │  │
│  │  XXL-Job 执行监控   (AOP 切面)                     │  │
│  │  HTTP 请求          (Micrometer 自动)               │  │
│  └─────────────────────────────────────────────────────┘  │
│                            ↓                               │
│  ┌─────────────────────────────────────────────────────┐  │
│  │              指标暴露层                              │  │
│  │  /actuator/prometheus  (Prometheus 格式)             │  │
│  │  /metrics/json         (JSON 格式，可选)              │  │
│  └─────────────────────────────────────────────────────┘  │
│                            ↓                               │
│  ┌─────────────────────────────────────────────────────┐  │
│  │              标签增强层                              │  │
│  │  application 标签 (区分不同服务)                     │  │
│  │  framework 标签   (标识框架来源)                     │  │
│  └─────────────────────────────────────────────────────┘  │
└────────────────────────────────────────────────────────────┘
                            ↓
              Prometheus 服务器 → Grafana 可视化
                            ↓
                   Alertmanager → 飞书/邮件告警
```

## 模块结构

```
instancescale-monitor/
├── src/main/java/com/instancescale/monitor/
│   ├── config/
│   │   ├── MonitorAutoConfiguration.java        # 主自动配置
│   │   ├── MonitorProperties.java               # 配置属性
│   │   ├── MonitorEnvironmentPostProcessor.java # 自动补充 Actuator 配置
│   │   └── MonitorMeterRegistryCustomizer.java  # 公共标签
│   ├── endpoint/
│   │   └── MetricsJsonController.java           # JSON 指标 API
│   └── metrics/
│       ├── MonitorCoreMetricsBinderConfiguration.java  # 核心指标补绑
│       ├── ThreadPoolMetricsRegistrar.java             # 线程池监控
│       ├── RedissonMetricsBinder.java                  # Redisson 指标
│       ├── RocketMQMetricsBinder.java                  # RocketMQ 指标
│       └── XxlJobMetricsAspect.java                    # XXL-Job AOP
└── pom.xml
```

## 条件装配自动生效说明

| 功能 | 触发条件 | 是否自动 |
|------|----------|----------|
| JVM 指标 | classpath 存在 Micrometer + 开关打开 | ✅ |
| HikariCP | 存在 HikariDataSource Bean | ✅ |
| Redisson | 存在 RedissonClient Bean + 开关打开 | ✅ |
| RocketMQ | 存在 RocketMQTemplate Bean + 开关打开 | ✅ |
| 线程池 | 存在 ThreadPoolExecutor 等 Bean + 开关打开 | ✅ |
| XXL-Job | 存在 XxlJob 注解 + 开关打开 | ✅ |
| JSON API | 默认开启；`instancescale.monitor.api.enabled=false` 关闭 | ✅ |
| Prometheus 端点 | 自动补充到 `management.endpoints.web.exposure.include` | ✅ |

## 依赖

- Spring Boot 4.1.x
- Micrometer + Prometheus registry（必选）
- HikariCP / Redisson / RocketMQ / XXL-Job（可选，按 classpath 条件装配）
