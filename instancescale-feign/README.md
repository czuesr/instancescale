# instancescale-feign

OpenFeign 增强：重试、熔断、调用统计和请求头转发。登录态只转发 `Authorization: Bearer`。

坐标：`io.instancescale:instancescale-feign:1.0-SNAPSHOT`。

```yaml
instancescale:
  feign:
    enabled: true
    retry:
      enabled: true
    circuit-breaker:
      enabled: true
    statistics:
      enabled: true
```

熔断挂在 OpenFeign `Client` 调用路径上。熔断器 OPEN 时直接拒绝，不再访问下游。`GET /actuator/feignstats` 默认只读，并且只允许本机访问。全局空值兜底 `instancescale.feign.null-fallback.enabled` 默认关闭。
