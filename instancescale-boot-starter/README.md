# instancescale-boot-starter

开箱聚合 starter。引入后默认装配 Web 通用能力、追踪、监控、限流、锁、参数校验、重试、本地任务，以及 Redis / Redisson。

坐标：`io.instancescale:instancescale-boot-starter:1.0-SNAPSHOT`。

```xml
<dependency>
    <groupId>io.instancescale</groupId>
    <artifactId>instancescale-boot-starter</artifactId>
    <version>1.0-SNAPSHOT</version>
</dependency>
```

本地默认可访问 `GET /actuator/health`、`GET /actuator/prometheus`（本机和内网）和 `GET /metrics/json`（仅本机）。业务埋点用 `@Monitored` 或 `MonitoringFacade`。
