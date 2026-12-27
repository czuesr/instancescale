# instancescale-common

通用工具及横切关注点模块。坐标：`io.instancescale:instancescale-common:1.0-SNAPSHOT`。当前构建基线是 Spring Boot 4.1.4、JDK 17。

## 功能

- **登录校验** — `@RequireUserLogin` 在方法执行前确认当前请求已建立用户上下文
- **用户上下文** — `UserContext` 基于 `ThreadLocal` 保存当前用户号
- **全局异常处理** — `GlobalExceptionHandler` 把业务异常映射为 HTTP 状态和 `ApiResult`
- **请求体上限** — 非 multipart 请求默认限制 1MB，超限返回 413
- **安全响应头** — 默认写入 CSP、`X-Frame-Options`、`nosniff`

模板默认不信任明文 `userNo` 请求头。只有打开 `instancescale.security.bind-user-no-header` 后才会读取该头，并且必须配置 `instancescale.security.gateway-token`。只配置网关令牌不会重新打开明文身份头。

## 使用

```java
@RequireUserLogin
@GetMapping("/profile")
public ApiResult<UserProfile> getProfile() {
    UserContext current = UserContext.get();
    // ...
}
```
