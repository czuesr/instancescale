# InstanceScale 基建范围

定位：**多实例高并发微服务框架**。命名 **InstanceScale**（包名 `com.instancescale` / Maven `io.instancescale:instancescale-*` / 配置前缀 `instancescale.*`）。

默认只提供通用技术能力。业务模块与 AI 套件保留在 BOM 中，不进入默认反应堆。

## 分层

| 层 | 模块 | 默认构建 | 说明 |
|---|---|---|---|
| **Core** | parent, model-*, common-*, boot-starter, lock, cache, crypto, parameterValid, retry, rate-limiter, trace, monitor | ✅ | 任意 Spring Boot 服务可只引 Core 或 boot-starter |
| **Platform** | rocketmq, feign, job, file-starter, alert, userlog | ✅ | 消息、RPC、任务、文件、告警、操作日志 |
| **Extended** | excel, datascope, tenant, generatecode | profile `extended` | 企业扩展 |
| **Business** | feed | profile `business` | 内容流收件箱 / 发件箱 / 点赞，属于业务能力 |
| **AI** | ai-skill, ai-a2a-starter, ai-gateway, mcp-client | profile `ai` | Agent / A2A / MCP |
| **Sample** | instancescale-template | 否 | 骨架示例，单独构建 |

全量：`mvn -Pall install`。

## 设计原则

1. **SPI 默认安全**：如 `claimForSend` 默认 false，业务必须显式原子 claim。
2. **FAILED 可补偿**：`LocalMessageFailedHandler` 供业务回滚副作用。
3. **网关身份**：默认不绑定明文 `userNo`。打开 `instancescale.security.bind-user-no-header` 后必须配置 `instancescale.security.gateway-token` + `X-InstanceScale-Gateway-Token`（仍接受历史头 `X-Sy-Gateway-Token`）。`prod` 且开启明文头时令牌不能为空。
4. **有界资源**：线程池 / 分页 / 限流均有上限；禁止无界队列作默认。
5. **配置前缀统一** `instancescale.*`。
6. **监控默认齐全**：Prometheus、JSON 快照、`@Monitored`、`MonitoringFacade` 随 boot-starter 进入业务服务。
7. **扩展能力显式开启**：tenant / datascope / Feign 空值兜底默认关闭，避免静默改写 SQL 或吞掉远程失败。

## 裁剪建议

- 纯 REST 小服务：`instancescale-boot-starter`
- 需要消息与文件：再加 `instancescale-rocketmq` + `instancescale-file-starter`
- 内容流业务：`-Pbusiness` 后引入 `instancescale-feed`
- Agent：`-Pai` 后引入 AI 四件套
