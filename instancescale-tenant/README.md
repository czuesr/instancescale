# instancescale-tenant

MyBatis-Plus 多租户行过滤 + `@IgnoreTenant`。坐标 `io.instancescale:instancescale-tenant`。

## 启用

扩展模块，**默认关闭**。

```yaml
instancescale:
  tenant:
    enabled: true
```

默认 `ThreadLocalTenantIdProvider`：在请求入口 `setTenantId(...)`，结束时 `clear()`。也可自行提供 `DefaultTenantLineHandler.TenantIdProvider` Bean。

`@IgnoreTenant` 会临时跳过租户条件；默认 Provider 已实现 `TenantIdStateHolder`。
