# instancescale-userlog

基于 `@UserLog` 的用户操作审计。默认把日志发到 RocketMQ，由消费端落库；没有 MQ 时回落到日志输出。

坐标：`io.instancescale:instancescale-userlog:1.0-SNAPSHOT`。

```java
@UserLog(action = UserActionType.UPDATE, desc = "修改资料")
public void update(UserApiReqDTO req) { ... }
```

记录内容会脱敏密码字段。TraceId 取自 `TraceContext`，客户端 IP 把 IPv6 回环规范成 `127.0.0.1`。
