# InstanceScale 架构

InstanceScale 是一组面向多实例部署的 Spring Boot 4.1 starter，Maven 坐标 `io.instancescale:*:1.0-SNAPSHOT`，包名 `com.instancescale`。业务服务按 `instancescale-template` 的四层落代码。Starter 本身是库：`config` 自动装配、`core` 算法、`spi` 扩展点，不伪装成领域聚合。

父工程 `pom.xml` 聚合各模块。`instancescale-parent` 管 BOM（Spring Boot 4.1.4 / Spring Cloud 2025.1.6）。`instancescale-template` 单独构建，不进聚合反应器。

## 分层（业务应用）

模板模块与 DDD 层的对应关系：

| DDD 层 | 模板模块 | 放什么 | 不放什么 |
|---|---|---|---|
| api | `instancescale-template/instancescale-api` | 接口、DTO、Feign、错误码、MQ body | Controller、SQL、Redis |
| application | `instancescale-bizservice` 的 `service.api` | 用例编排、事务边界 | Mapper、HTTP 注解 |
| domain | `instancescale-bizservice` 的 `service.domain` | 领域规则与领域服务 | 框架自动配置 |
| infrastructure | `instancescale-template/instancescale-infrastructure` | PO、Mapper、Dao、外部适配 | 对 Controller 的依赖 |

依赖方向只允许从上到下：`apiserver` → `bizservice` → `infrastructure`，`api` 被各层引用。领域层不反向依赖 Controller。

Starter 内部分层固定为：

```text
config/     @AutoConfiguration + @ConfigurationProperties
core/       算法与模板（FeedTimeline、RedisRateLimiter、LocalMessageTemplate）
spi/        业务可替换接口（RateLimiter、IdempotentStrategy）
aop/ web/   注解切面与 429 等 Web 适配
```

自动配置登记在各模块 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`。开关统一 `instancescale.<module>.enabled`，缺省为开。

## 模块地图

| 模块 | 热路径职责 | 共享态 |
|---|---|---|
| `instancescale-model` | `ApiResult` / `Page` / `ErrorCode` | 无 |
| `instancescale-common` | 登录切面、全局异常、`UserContext` | 请求线程 |
| `instancescale-cache` | Redis + Caffeine，`FallbackCache` | Redis；L1 仅本 JVM |
| `instancescale-boot-starter` | 开箱聚合：监控、限流、锁、任务、追踪 | 随子模块 |
| `instancescale-feed` | 业务模块（`-Pbusiness`）：收件箱 / 发件箱 / 点赞 Lua | Redis ZSET / SET |
| `instancescale-rate-limiter` | `@RateLimit` → 429 | 默认 Redis 滑动窗口 |
| `instancescale-rocketmq` | Producer、Consumer、本地消息表、幂等 | DB + RocketMQ + Redis |
| `instancescale-lock` | Redisson 锁、防重复提交 | Redis |
| `instancescale-monitor` | Micrometer / Prometheus、Hikari 绑定 | 本进程指标 |

`instancescale-model` 是叶子。`instancescale-common`、`instancescale-lock`、`instancescale-parameterValid` 依赖 model。`instancescale-cache`、`instancescale-feed`、`instancescale-rate-limiter` 不依赖其它 instancescale 业务模块。

AI 四个模块（`instancescale-ai-skill`、`instancescale-ai-a2a-starter`、`instancescale-ai-gateway`、`instancescale-mcp-client`）不进入默认反应堆，使用 `-Pai` 或 `-Pall` 构建。它们是快照能力：进程内 Skill 路由、Agent Card、按 URL 编排、MCP → `ToolCallback`。网关启动时拉静态 Card，不接 Nacos。没有可引用的吞吐数字。边界见 [docs/AGENT.md](docs/AGENT.md)。

## 一次调用怎么穿过 starter

```text
HTTP
  → @RateLimit          RateLimitAspect → RateLimiter.tryAcquire
  → Controller          业务模块
  → @Cacheable          FallbackCache：先 Caffeine，再 Redis
  → Domain              FeedTimeline / LikeGuard / LocalMessageTemplate
  → Infrastructure      Redis pipeline / Lua，或本地消息表 + RelayTask
```

限流实现由 `instancescale.ratelimit.mode` 选择，默认 `REDIS` + 滑动窗口：

- `REDIS` + `SLIDING`（默认）：`RedisSlidingWindowRateLimiter`，Lua ZSET，多实例共享同一窗口。
- `REDIS` + `FIXED`：`RedisRateLimiter`，Lua `INCR` + 首次 `EXPIRE`，**固定窗口**。
- `MEMORY`：`InMemoryRateLimiter`，时间戳队列。只在本 JVM 生效；副本数 N 时配额约放大 N 倍。

Redis 模板缺失时，自动配置从 REDIS 降级到内存实现，并打 warn 日志。

## 多实例

进程内结构（Caffeine、内存限流桶、`InMemoryRateLimiter` 的 `ConcurrentHashMap`）不跨副本。会话、计数、幂等、Feed 时间线放 Redis；可靠投递放业务库本地消息表，由 `LocalMessageRelayTask` 每 5 秒中继到 RocketMQ。消费幂等走 `RedisIdempotentStrategy`（`SETNX` + CAS Lua）。

本地消息状态：`PENDING` → `claimForSend` → `SENDING` → `SENT`；重试耗尽为 `FAILED`。`claimForSend` 默认返回 false，未实现时中继会跳过发送，业务侧必须实现原子 claim。

## 本仓库不宣称的事

Starter 没有集群压测报告，文档不写 QPS 或未测量的 p99。容量口径以消费方自己的压测文件为准。当前基线是 Spring Boot 4.1.4，升级跟踪见 `UPGRADE.md`。

## 相关文档

- [HOTPATH.md](HOTPATH.md) — 真实类路径与 RTT
- [CODING-STANDARD.md](CODING-STANDARD.md) — 阿里巴巴 Java 要点与 starter 约定
- [MONITORING.md](MONITORING.md) — 业务指标监测与本地看板
- [instancescale-feed/README.md](instancescale-feed/README.md)
- [instancescale-rate-limiter/README.md](instancescale-rate-limiter/README.md)
- [instancescale-rocketmq/README.md](instancescale-rocketmq/README.md)
