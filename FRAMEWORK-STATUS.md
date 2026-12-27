# FRAMEWORK-STATUS.md

> 开源基线：Apache-2.0、CONTRIBUTING、SECURITY、CI。Maven Central 尚未发布。当前构建是 Spring Boot 4.1.4 + Spring Cloud 2025.1.6；升级说明见 [UPGRADE.md](UPGRADE.md)。

> 基线更新时间: 2026-12-22（Spring Boot 4.1.4，迭代至第 20 轮）

## 当前结论

本地模板可以配合 Docker 依赖跑通登录、商品、订单、文件、Feign 自调用和操作日志。框架仍是 `1.0-SNAPSHOT`，没有发布到 Maven Central，也还不是带完整集群回归和长期兼容承诺的平台。容量以消费方自己的压测为准。

## 模块状态总览

默认反应堆只包含通用技术能力。Feed 走 `-Pbusiness`，AI 走 `-Pai`，扩展模块走 `-Pextended`，全量用 `-Pall`。

| 层 | 模块 | 说明 |
|---|---|---|
| Parent | instancescale-parent | BOM，Spring Boot 4.1.4 |
| Core | model / model-core / model-mybatis / common / common-core / common-starter / boot-starter | 模型、通用 Web、开箱聚合 |
| Core | lock / cache / retry / rate-limiter / trace / monitor / crypto / parameterValid | 锁、缓存、重试、限流、追踪、监控、加密、校验 |
| Platform | rocketmq / feign / job / file-starter / alert / userlog | 消息、调用、任务、文件、告警、操作日志 |
| Extended | excel / datascope / tenant / generatecode | 默认不进反应堆 |
| Business | feed | `-Pbusiness` |
| AI | ai-skill / ai-a2a-starter / ai-gateway / mcp-client | `-Pai`；A2A 与网关可选用 Nacos，默认关闭 |
| Template | instancescale-template | 单独构建的开箱示例 |

## 已验证

- 模板依赖：PostgreSQL 16、Redis 7、RocketMQ 5.3.2、MinIO。
- 模板默认配置可直接 `java -jar` 启动；生产检查见 [GETTING-STARTED.md](GETTING-STARTED.md)。
- 本机已验收 Nacos 3.1.1 三节点集群：双模板实例注册、配置下发、跨实例令牌，以及停掉一个节点后仍可发现。默认启动不连接 Nacos。
- `prod` profile 会拒绝本地默认数据库、Redis、MinIO 口令和演示字段密钥，并关闭演示账号登录。这些默认值只适合本机。
- Resilience4j 由 parent 钉在 2.4.0。Feign 使用 `resilience4j-spring-boot4`，不再引入会带入 `resilience4j-spring-boot3` 的 Cloud circuitbreaker starter。消费方若自行导入 Spring Cloud BOM，需要先导入 Resilience4j 2.4.0 BOM。
- 验证基线是 Boot 4.1.4 + Cloud 2025.1.6 + SCA 2025.1.0.0。SCA 官方兼容表仍写 Boot 4.0.x，4.1.4 以本仓库回归为准。

## 仍遗留的问题

| 优先级 | 问题 | 说明 |
|--------|------|------|
| P1 | Maven Central | 发布插件和 POM 元数据已准备。仍需验证 `io.instancescale` 命名空间，并把版本改成非 SNAPSHOT 后再上传。在此之前继续本地 `mvn install` |
| P2 | 网关集群 | 模板多实例令牌走 Redis；独立网关的集群路由仍需消费方环境验证 |
| P3 | 模板履约 | 支付走可扩展通道，默认 `mock`；发货仍是状态流转，没有接物流 |

历史升级记录见 [UPGRADE.md](UPGRADE.md) 与 [CHANGELOG.md](CHANGELOG.md)。
