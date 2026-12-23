# InstanceScale 监控

业务服务引入 `instancescale-boot-starter`（或单独引入 `instancescale-monitor`）后，默认具备指标采集、JSON 快照、Prometheus 暴露和业务埋点。

## 开箱能力

| 能力 | 入口 | 默认 |
|---|---|---|
| Prometheus | `GET /actuator/prometheus` | 开 |
| 指标 JSON 快照 | `GET /metrics/json` | 开 |
| 健康检查 | `GET /actuator/health` | 开 |
| HTTP 百分位直方图 | `http_server_requests_seconds_bucket` | 开 |
| 业务声明式埋点 | `@Monitored` | 开 |
| 业务编程式埋点 | `MonitoringFacade` | 开 |
| 限流计数 | `instancescale_ratelimit_allowed_total` / `instancescale_ratelimit_rejected_total` | 有 Actuator 时 |
| 本地任务 | `instancescale_job_executions_total` | 引入 job 时 |

## 业务埋点

```java
@Monitored("order.create")
public OrderResDTO create(OrderCreateDTO req) { ... }

monitoring.increment("order.paid", "channel", "app");
monitoring.record("order.create", costMs);
```

指标会出现在 `/actuator/prometheus` 与 `/metrics/json`，名称带 `instancescale.` 前缀（`@Monitored` / `MonitoringFacade` 使用 `instancescale.monitor.metrics-prefix`）。

## 本地看板

```powershell
docker compose --profile observe up -d
```

- Prometheus: http://localhost:9090
- Grafana: http://localhost:3000 （默认账号 `admin` / `admin`）

抓取目标默认是宿主机 `host.docker.internal:8080`。先启动业务应用，再打开 Grafana 的 **InstanceScale Overview**。

告警规则在 `instancescale-monitor/src/main/resources/prometheus/alerts.yml`，按 `application` 标签聚合，不绑定某一个示例服务名。

## 常用配置

```yaml
instancescale:
  monitor:
    enabled: true
    api:
      enabled: true
      path: /metrics/json
```

模板的 `prod` profile 默认关闭 `/metrics/json`，并且只暴露 `health` 与 `info`。其它服务上线时设置 `instancescale.monitor.api.enabled=false`，并显式写出 `management.endpoints.web.exposure.include`。未配置该项时，监控模块默认补上 `prometheus`。`/actuator/prometheus` 默认只接受本机和内网来源，方便 Compose 里的 Prometheus 抓取宿主机应用。
