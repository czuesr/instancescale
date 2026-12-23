# InstanceScale 热路径

只列请求或中继上真正打到 Redis / MQ 的类。RTT 指一次 Redis 往返。本仓库没有 starter 级压测，下表不写 QPS，也不写未测量的 p99。

## 限流（每次 `@RateLimit` 方法）

| 步骤 | 文件 | 往返 |
|---|---|---|
| 切面解析 SpEL，再 `tryAcquire` | `instancescale-rate-limiter/src/main/java/com/instancescale/ratelimit/aop/RateLimitAspect.java` | 无 I/O |
| Redis 滑动窗口（默认 `mode=redis`） | `.../core/RedisSlidingWindowRateLimiter.java` | **1** Lua（ZSET） |
| Redis 固定窗口（兼容） | `.../core/RedisRateLimiter.java` 的 `INCR_SCRIPT` | **1** Lua |
| 内存滑动窗口 | `.../core/InMemoryRateLimiter.java` | **0**（本 JVM） |

超限抛 `RateLimitExceededException`，`RateLimitAdvice` 转 HTTP 429。键前缀 `instancescale:ratelimit:`。固定窗口在窗口边界可放行接近 `2 × limit`；默认请用滑动窗口。

## Feed

| 步骤 | 文件 | 往返 |
|---|---|---|
| 读：inbox ∪ 大 V outbox | `instancescale-feed/.../core/FeedTimeline.java` `scrollMerge` → `collectPipelined` | **1** pipeline（每条 key 一次 `ZREVRANGE`） |
| 写发件箱 | 同文件 `writeOutbox`，脚本 `OUTBOX_WRITE` | **1** Lua：`ZADD` + `EXPIRE` + `ZREMRANGEBYRANK` |
| 写收件箱 | 同文件 `pushToInboxes` | **1** pipeline；每个粉丝 3 条命令（`ZADD` / `EXPIRE` / trim） |
| 点赞 toggle | `instancescale-feed/.../core/LikeGuard.java` `toggle` | **1** Lua：`SISMEMBER` 后 `SREM` 或 `SADD` |
| 列表点赞态 | 同文件 `areLiked` | **1** pipeline `SISMEMBER`。失败才退回逐条 `isLiked` |

`scrollMerge` 在进程内按 score 归并、同分用 offset 去重，并把 offset 限制在 500。默认页大小、TTL、大 V 阈值在 `FeedProperties`（`celebrityFanThreshold` 默认 100）。谁该 push、谁该只写 outbox，由业务在调用前用 `shouldPush(fanCount)` 决定；starter 不扫粉丝表。

键：`instancescale:feed:inbox:{ownerId}`、`instancescale:feed:outbox:{authorId}`、`instancescale:feed:like:{contentId}`。

## 缓存读

`instancescale-cache/.../core/FallbackCache.java` 的 lookup：先本机 Caffeine（无网络），未命中再读 Redis 并回填 L1。Redis 异常时 `RedisHealthChecker` 标记不健康，后续读停在 L1。L1 不跨实例；失效广播走可选的 `CacheInvalidateProducer`，那是一致性路径，不是读放大路径。

## 消息

| 步骤 | 文件 | 延迟 |
|---|---|---|
| 事务内落库 | `instancescale-rocketmq/.../localmessage/core/LocalMessageTemplate.java` `sendInTransaction` | 与业务事务同一次 DB 提交，不在请求里等 Broker |
| 中继 | `.../localmessage/task/LocalMessageRelayTask.java` | `@Scheduled` 默认 **5000ms** `fixedDelay`；每轮最多 100 条；`claimForSend` 失败则跳过 |
| 发送 | `.../core/producer/DefaultMessageProducer.java` | `RocketMQProperties` 发送超时默认 **3000ms**，重试 2 次 |
| 消费幂等 | `.../idempotent/RedisIdempotentStrategy.java` | 抢占 / 确认 / 失败释放各 **1** Lua |

中继间隔是调度延迟，不是接口 RTT。消费失败按注解 `maxReconsumeTimes` 再入队，仍失败进 `AbstractDeadLetterHandler`。幂等键前缀由 `RocketMQProperties` 决定，状态值 `CONSUMING` / `CONSUMED`。

## 不要外推的数字

上述“1 次 pipeline”是命令合并，不是耗时承诺。一次 pipeline 的墙钟时间取决于 Redis RTT 与命令条数（粉丝批越大，单次 pipeline 越长）。简历和对外说明只引用消费方压测文件里实际打印的数。
