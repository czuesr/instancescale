# InstanceScale 编码规范

适用 `com.instancescale` 下的 starter 与 `instancescale-template`。规则对齐《阿里巴巴 Java 开发手册》里和本仓库直接相关的条目，并加上 starter 约定。新代码按下面写；文末列出现有偏离，不要再复制。

## 并发与线程池

生产线程池使用 `ThreadPoolExecutor`（或 Spring `ThreadPoolTaskExecutor`）：有界队列、有名字的 `ThreadFactory`、明确的拒绝策略、容器销毁时 `shutdown`。

禁止用 `Executors.newFixedThreadPool` / `newCachedThreadPool` / `newSingleThreadScheduledExecutor` 创建业务池。`newCachedThreadPool` 队列无界，故障时会把堆打满。

定时任务优先 Spring `@Scheduled`。需要自管调度器时，同样手写有界池，并在关闭钩子里停掉。

## 日志与异常

- `main` 与业务路径用 SLF4J，不使用 `System.out` / `System.err`。
- 禁止空 `catch`。捕获后要么带上下文打日志并转为领域异常，要么说明降级语义再返回明确结果。
- Redis 限流 `exec` 失败记 warn 并返回 `null`。`tryAcquire` 按 `instancescale.ratelimit.fail-open` 决定放行或拒绝，默认拒绝。需要保可用时再显式打开 fail-open。
- 不要 `catch (Exception e) {}` 后继续当作成功。`FeedTimeline` 写失败打 error 并带 `contentId`，调用方要知道写路径可能丢更新。

## 常量、API、包名

- 魔法数字提成有名常量或配置项。窗口秒数、页大小、trim 长度、重试退避基数走 `FeedProperties` / `RocketMQProperties`，或类内 `static final`（如收件箱 offset 上限 500、中继批大小 100）。
- 对外 public 类型、注解属性、SPI 方法写 Javadoc：参数、返回值、失败时的行为。`@RateLimit`、`RateLimiter`、`LocalMessageTemplate.sendInTransaction` 是样例。
- 包名全小写、单词连续：`com.instancescale.ratelimit`，不要 `com.instancescale.RateLimit` 或下划线。模块目录名保持现有坐标（`instancescale-parameterValid` 是历史目录，Java 包仍是小写）。

## Starter 约定

1. 配置前缀 `instancescale.<module>`，类名 `*Properties`，`@ConfigurationProperties`。
2. 入口类 `*AutoConfiguration`，`@AutoConfiguration`，条件：`@ConditionalOnProperty(prefix=..., name="enabled", havingValue="true", matchIfMissing=true)`。
3. 业务可替换的 Bean 加 `@ConditionalOnMissingBean`，让宿主覆盖。
4. Redis 实现与进程内实现都实现同一个 SPI（`RateLimiter`、`IdempotentStrategy`）。多实例默认走 Redis；内存实现只给单进程和测试。
5. Web 适配（例如 `RateLimitAdvice` → HTTP 429）加 `@ConditionalOnWebApplication`，库本身不强制 Servlet。
6. 自动配置类写入 `AutoConfiguration.imports`，不要再依赖已废弃的 `spring.factories`。
7. 热路径用 Lua 或 `executePipelined` 把多次往返收成 1 次 RTT。见 [HOTPATH.md](HOTPATH.md)。
8. 业务应用分层见 [ARCHITECTURE.md](ARCHITECTURE.md)：api 不访问存储，domain 不依赖 Controller。

## 现有偏离（新代码不要照抄）

| 位置 | 问题 | 新代码怎么做 |
|---|---|---|
| 依赖方 `AgentApiController` 的 SSE 池 | `Executors.newCachedThreadPool` | 有界 `ThreadPoolExecutor`，队列和拒绝策略写明 |

公共 API 变更保持源码兼容：默认方法、默认配置值与现有 `1.0-SNAPSHOT` 调用方一致。不要为了“统一风格”改 Redis 固定窗口的语义；窗口算法差异写在模块 README，不写进口头上的“都是滑动窗口”。

## 事务、序列化、测试

- 跨表写入使用 `@Transactional(rollbackFor = Exception.class)`。`LocalMessageTemplate.sendInTransaction` 是样例：业务失败抛受检包装后的 `LocalMessageException`，不能只把消息标成 `FAILED` 还让事务提交。
- JSON 用 Jackson 或 fastjson2。不要新增 fastjson 1.x 的 import。Redis 值对象走 starter 里已有的序列化器，业务不要再写一套 `ObjectMapper` 日期格式。
- 单测不访问外网。需要 Redis 语义时优先断言 Lua 文本或用嵌入式替身；连真 Redis 的测试必须能跳过。参考 `instancescale-rate-limiter` 的三组测试：内存窗口、切面、429。
- 日志占位用 `{}`，不拼接字符串。参数里带业务键（`messageId`、`contentId`），不带密钥和完整报文。
- 配置项有默认值，写在 `*Properties` 字段上，而不是散落在 `if (x == 0) x = 100`。时间用 `Duration`，对外仍可以暴露秒，但转换放在一处（`FeedProperties.getTimelineTtl()`）。

模块 `pom.xml` 的版本走 parent BOM，不在子模块里写死 Spring 版本。

## 命名

类是名词：`FeedTimeline`、`RedisRateLimiter`。方法是动词：`tryAcquire`、`scrollMerge`、`claimForSend`。布尔方法用 `is` / `should` / `try`。SPI 接口不带 `I` 前缀，实现类带技术前缀（`Redis`、`InMemory`、`Default`）。自动配置类以 `AutoConfiguration` 结尾，和 `spring.factories` 时代的 `*Configuration` 混在同一个模块时，新类走 `AutoConfiguration`。

测试方法名写结果：`secondInstanceDoesNotStealLiveDrainClaim` 这种风格。不要 `test1`。断言窗口算法时写明固定还是滑动，避免以后再把 Redis `INCR` 测成滑动窗口。
