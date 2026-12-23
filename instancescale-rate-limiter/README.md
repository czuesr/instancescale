# instancescale-rate-limiter

方法级限流。注解 `@RateLimit` 由 `RateLimitAspect` 拦截，超限抛 `RateLimitExceededException`，Web 应用由 `RateLimitAdvice` 转 **HTTP 429**。

坐标：`io.instancescale:instancescale-rate-limiter:1.0-SNAPSHOT`。前缀 `instancescale.ratelimit`，`enabled` 默认 true，`mode` 默认 `REDIS`，`algorithm` 默认 `SLIDING`。

## 两种窗口（不要混）

| `mode` | 类 | 算法 | 多实例 |
|---|---|---|---|
| `redis`（默认） | `RedisSlidingWindowRateLimiter` | **滑动窗口** ZSET | 多实例共享 |
| `redis` + `algorithm=FIXED` | `RedisRateLimiter` | **固定窗口**。Lua：`INCR`，计数第一次为 1 时 `EXPIRE` | 共享计数，1 RTT |
| `memory` | `InMemoryRateLimiter` | **滑动窗口**。按 key 保留窗口内时间戳 | 每 JVM 一份配额 |

固定窗口在整秒边界可能放行接近两倍 `limit`。默认 Redis 滑动窗口跨进程共享计数。Redis 异常时 `fail-open` 默认 false（拒绝）；设为 true 则放行。配了 redis 却没有 `StringRedisTemplate` 时，自动配置降级到内存实现并打 warn。有 `MeterRegistry` 时记录 `instancescale.ratelimit.allowed` / `instancescale.ratelimit.rejected`。

键：`instancescale:ratelimit:` + 解析后的 key。

## 用法

```java
@RateLimit(key = "'chat:' + #id", limit = 20, windowSeconds = 60)
public Flux<String> chat(ChatReqDTO req) { ... }
```

`key` 支持字面量，或 SpEL（`#参数名`、`p0..pN`）。空 key 抛 `IllegalArgumentException`。默认 `limit=100`、`windowSeconds=60`。

## 类路径

```text
src/main/java/com/instancescale/ratelimit/
  annotation/RateLimit.java
  aop/RateLimitAspect.java
  spi/RateLimiter.java
  core/RedisRateLimiter.java
  core/InMemoryRateLimiter.java
  config/RateLimitAutoConfiguration.java
  config/RateLimitProperties.java
  web/RateLimitAdvice.java
  exception/RateLimitExceededException.java
```

`InMemoryRateLimiter` 每 30 秒扫掉空桶。清理线程目前用 `Executors.newSingleThreadScheduledExecutor`（守护线程）。这是进程内实现的历史写法；业务服务的生产池不要照抄，见 [CODING-STANDARD.md](../CODING-STANDARD.md)。

## 测试

`InMemoryRateLimiterTest` 覆盖滑动窗口淘汰。`RateLimitAspectTest` 覆盖放行与超限。`RateLimitAdviceTest` 覆盖 429 响应体。Redis 脚本不在单测里连真 Redis。
