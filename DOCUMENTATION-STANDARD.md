# InstanceScale 文档规范

对齐《阿里巴巴 Java 开发手册》里和本仓库相关的注释条款。编码规则仍以 [CODING-STANDARD.md](CODING-STANDARD.md) 为准。本文件只规定文档落在哪里。

## Public API 必须有 Javadoc

对外 public 类型（类、接口、枚举、注解）写类级 Javadoc：这个类型做什么、关键约束、失败或降级时怎样。

对外 public 方法写参数、返回值，以及异常或降级语义。样例：`@RateLimit`、`RateLimiter`、`LocalMessageTemplate.sendInTransaction`、`FeedTimeline`。

自动配置类写明开关（`instancescale.<module>.enabled`）、生效条件（Redis、Web、`mode`）和注册了哪些 Bean。

缺注释的 public 类型只补 Javadoc，不借补注释改逻辑、默认值或 Redis 命令。

## 模块包要有 package-info

每个对外包写 `package-info.java`（中文即可）：这个包做什么、和 `config` / `core` / `spi` 的边界、失败语义一句话。

当前已覆盖的包：

| 模块 | 包 |
|---|---|
| instancescale-feed | `com.instancescale.feed.core`、`com.instancescale.feed.config` |
| instancescale-rate-limiter | `com.instancescale.ratelimit.core`、`com.instancescale.ratelimit.config` |
| instancescale-retry | `com.instancescale.retry.aspect` |
| instancescale-job | `com.instancescale.job.local`、`com.instancescale.job.config` |
| instancescale-trace | `com.instancescale.trace` |
| instancescale-file-starter | `com.instancescale.file.config`、`com.instancescale.file.service` |

新 starter 的 `core`、`config`、`spi` 同样补 `package-info`，不要只在 README 里出现包名。

## 三份指针

行为、热路径和分层不要在每个类注释里各抄一份。类注释用 `{@code}` 指向配置项；表格式的清单改下面三份：

| 变更 | 更新 |
|---|---|
| 默认行为、算法、开关 | [CAPABILITY.md](CAPABILITY.md) |
| Redis / MQ 往返、键、失败语义 | [HOTPATH.md](HOTPATH.md) |
| 分层、模块边界、自动装配结构 | [ARCHITECTURE.md](ARCHITECTURE.md) |
| 调用示例与默认值 | 该模块的 `README.md` |

新增键、指标名或 TTL 时，模块 README 和 `HOTPATH.md` 至少有一处能查到。

## 口径

注释和文档跟代码走。固定窗口不要写成滑动窗口；`failOpen` 的默认值以 `RateLimitProperties` 为准。口径冲突时改文档，不改已发布的默认行为。

`target/` 里生成的 javadoc 不是源码文档，不要把它当规范提交。
