# instancescale-lock

基于 Redisson 的分布式锁与防重复提交模块。

## 功能

- **`@DistributedLock`** — 分布式锁注解，支持自定义等待时间和锁 Key
- **`@PreventDuplication`** — 防重复提交注解，基于 SpEL 表达式动态生成锁 Key，重复请求抛出 `InstanceScaleException(PREVENT_DUPLICATION)`
- **SpEL 动态 Key** — `CustomerEvaluator` 基于 `CachedExpressionEvaluator` 解析 SpEL 表达式，支持方法参数引用

## 依赖

| 依赖 | 版本 |
|------|------|
| Spring Boot | 4.1.4 |
| Java | 17 |
| Redisson | 4.7.0 |
| instancescale-model | 1.0-SNAPSHOT |

## 使用

### 分布式锁

```java
@DistributedLock(waitTime = 3000, key = "'order:' + #orderId")
public void processOrder(Long orderId) {
    // 临界区代码
}
```

### 防重复提交

```java
@PreventDuplication(
    key = "'submit:' + #req.orderNo",
    expireSeconds = 5,
    waitTimeMillis = 200,
    message = "请勿重复提交"
)
public ApiResult<Void> submit(@Valid @RequestBody OrderSubmitReq req) {
    // 业务逻辑
}
```

## 配置

Redisson 在 classpath 且容器中有 `RedissonClient` 时，切面默认注册，前缀为 `dl:` / `pd:`。

```yaml
instancescale:
  lock:
    distributed-lock-prefix: "dl:"
    prevent-duplication-prefix: "pd:"
```

旧键 `spring.redis.key.prefix.distributedLock` / `preventDuplication` 仍然有效。

## 包结构

```
com.instancescale.lock
├── annotation/          # 注解定义
├── aspect/              # AOP 切面实现
└── config/              # 配置类、SpEL 解析器
```
