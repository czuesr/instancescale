# InstanceScale

多实例高并发微服务框架。坐标 `io.instancescale:instancescale-*:1.0-SNAPSHOT`，包名 `com.instancescale`，配置前缀 **`instancescale.*`**。许可证：[Apache-2.0](LICENSE)。

默认反应堆只包含通用技术能力。业务 Feed 与 AI 套件分别走 `-Pbusiness` / `-Pai`，全量安装用 `-Pall`。

同一服务按多实例部署，热路径覆盖限流、本地消息、锁与缓存。容量以消费方压测文档为准。

[Getting Started](GETTING-STARTED.md) · [SCOPE](SCOPE.md) · [CAPABILITY](CAPABILITY.md) · [HOTPATH](HOTPATH.md) · [ARCHITECTURE](ARCHITECTURE.md) · [MONITORING](MONITORING.md) · [UPGRADE](UPGRADE.md) · [RELEASING](RELEASING.md) · [CONTRIBUTING](CONTRIBUTING.md) · [SECURITY](SECURITY.md) · [CHANGELOG](CHANGELOG.md)

## 当前状态

当前构建基线是 Spring Boot 4.1.4、Spring Cloud 2025.1.6、Spring Cloud Alibaba 2025.1.0.0、JDK 17。兼容说明见 [UPGRADE.md](UPGRADE.md)。框架已经能作为 starter 套件接入：默认模块隔离、监控开箱、限流/锁/任务的多实例默认路径都在。它还不是已经发布到 Maven Central、带完整集群回归和长期兼容承诺的平台。使用前请读 [GETTING-STARTED.md](GETTING-STARTED.md) 的生产前检查。

## 模块

| 层 | 模块 | 说明 |
|---|---|---|
| Core | model / common / boot-starter / lock / cache / retry / rate-limiter / trace / monitor / crypto / parameterValid | 通用底座与开箱聚合 |
| Platform | rocketmq / feign / job / file-starter / alert / userlog | 微服务热路径 |
| Extended | excel / datascope / tenant / generatecode | `mvn -Pextended install` |
| Business | feed | `mvn -Pbusiness install` |
| AI | ai-skill / ai-a2a-starter / ai-gateway / mcp-client | `mvn -Pai install` |

骨架：`instancescale-template`（单独构建）。

## 依赖

```xml
<dependency>
    <groupId>io.instancescale</groupId>
    <artifactId>instancescale-boot-starter</artifactId>
    <version>1.0-SNAPSHOT</version>
</dependency>
```

```yaml
instancescale:
  security:
    gateway-token: ${INSTANCESCALE_SECURITY_GATEWAY_TOKEN:}
  ratelimit:
    mode: redis
    algorithm: sliding
    fail-open: false
  job:
    mode: local
  monitor:
    enabled: true
  rocketmq:
    local-message:
      enabled: true   # 业务必须实现 claimForSend
```

引入后即可访问：

- `GET /actuator/prometheus`（默认本机和内网）
- `GET /metrics/json`
- `GET /actuator/health`

业务方法用 `@Monitored("order.create")` 或注入 `MonitoringFacade` 上报指标。

## 快速开始

```bash
git clone https://github.com/czuesr/instancescale.git
cd instancescale
mvn -B -Pall install
docker compose --profile deps up -d
docker compose --profile observe up -d
mvn -B -f instancescale-template/pom.xml clean test package
```

Windows：

```powershell
.\scripts\up.ps1
docker compose --profile deps up -d
```

模板服务、指标验证和生产前检查见 [GETTING-STARTED.md](GETTING-STARTED.md)。

## 开发

```bash
mvn -B -Pall test
```

贡献流程见 [CONTRIBUTING.md](CONTRIBUTING.md)。
