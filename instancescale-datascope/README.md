# instancescale-datascope

基于 `@DataScope` 的行级数据权限。坐标 `io.instancescale:instancescale-datascope`。

## 启用

扩展模块，**默认关闭**。

```yaml
instancescale:
  datascope:
    enabled: true
```

启用后会把 `DataScopeInnerInterceptor` 注册进 `MybatisPlusInterceptor`。Mapper 方法标注 `@DataScope`，并结合 `UserContext` 权限集合过滤结果。
