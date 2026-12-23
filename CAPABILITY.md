# InstanceScale 基建能力

| 模块 | 要点 |
|---|---|
| **boot-starter** | 聚合 common / monitor / trace / 限流 / 锁 / 校验 / 重试 / 任务 / Redis / Redisson |
| **rate-limiter** | 默认 `mode=redis` + **滑动窗口**；`algorithm=FIXED` 兼容；`fail-open` 默认 false；放行/拒绝计数 |
| **retry** | 指数退避 + 抖动；失败抛出原异常 |
| **lock** | `@PreventDuplication` 使用 `expireSeconds` 作为持锁窗口 |
| **job** | 默认本地 `@AutoJob` Cron；有 Redisson 时跨实例互斥；`mode=xxl` 可选 |
| **file-starter** | Content-Type 白名单；禁路径穿越；对象名加随机前缀；本地回落返回 `local://` |
| **feed** | 业务模块，默认不进反应堆；`-Pbusiness`；Micrometer + 点赞 Set TTL |
| **rocketmq** | `claimForSend` 默认 **false**；`LocalMessageFailedHandler` 业务补偿 SPI |
| **trace** | WebFlux `TraceWebFilter`；Gateway 拦截器 |
| **monitor** | Prometheus + `/metrics/json` + HTTP 直方图 + `@Monitored` + `MonitoringFacade` |
| **common** | `InstanceScaleException`；网关令牌校验 `instancescale.security.gateway-token` |
| **model** | `PageRequest` **pageSize ≤ 200** |
| **cache** | `enabled=false` → 独立 `NoOpCacheManager` 自动配置 |
| **alert** | Feishu 需显式 `channel=feishu`（不再 matchIfMissing） |
| **tenant** | 扩展模块，默认关闭；启用后用 `ThreadLocalTenantIdProvider`，须显式绑定租户 |
| **datascope** | 扩展模块，默认关闭；`DataScopeInnerInterceptor` 挂到 `MybatisPlusInterceptor` |
| **feign** | 全局空值兜底 `instancescale.feign.null-fallback.enabled` 默认 **false** |

```yaml
instancescale:
  ratelimit:
    mode: redis
    algorithm: sliding
    fail-open: false
  job:
    mode: local
    local-pool-size: 2
  monitor:
    enabled: true
    api:
      enabled: true
  file:
    policy:
      allowed-content-types: [image/jpeg, image/png, image/webp, video/mp4, video/webm, text/plain]
  feed:
    like-ttl: 180d
  security:
    gateway-token: ${INSTANCESCALE_SECURITY_GATEWAY_TOKEN:}
```
