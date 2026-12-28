# Changelog

本文件记录对使用者可见的变更。格式参考 [Keep a Changelog](https://keepachangelog.com/)。

## [Unreleased]

### Added

- 模板支付通道抽象：`PaymentChannel` / `PaymentGateway`，默认 `mock`，订单支付成功后才改为已支付。
- A2A Agent 可注册到 Nacos，AI Gateway 可订阅并在实例下线后移除；MCP HTTP 连接可用 Nacos 服务名解析地址。默认关闭。
- 模板本地消息仓储 `TemplateLocalMessageRepository`，以及与 `ProductPo` / `OrderPo` 对齐的 schema 和演示种子数据。
- Docker Compose `deps` 增加 RocketMQ NameServer 与 Broker。
- `instancescale-boot-starter`：聚合监控、追踪、限流、锁、校验、重试、本地任务、Redis 与 Redisson。
- 监控开箱能力：`/metrics/json`、HTTP 直方图、`@Monitored`、`MonitoringFacade`、通用 Prometheus 告警、本地 Grafana 看板。
- 本地 `@AutoJob` 在存在 Redisson 时跨实例互斥。
- 限流与任务执行指标。
- Apache-2.0 许可证、贡献指南、安全策略与 CI。

### Changed

- Feign 不再引入 Spring Cloud circuitbreaker starter，熔断只走 Resilience4j 2.4 的 Boot 4 模块。
- 模板在 Spring Cloud BOM 之前导入 Resilience4j 2.4.0 BOM，避免消费方工程把 Resilience4j 锁回 2.3.0。
- 兼容说明改为以本仓库验证过的 Boot 4.1.4 组合为准，并写明 SCA 官方表仍列 Boot 4.0.x。
- Parent 补齐 Maven Central 所需的 URL、开发者、SCM，以及 `-Pcentral` 发布配置。正式上传仍要先验证命名空间。门面模块补了公开类型，便于生成 sources 和 javadoc。
- 分布式锁切面在存在 `RedissonClient` 时默认启用；前缀改为 `instancescale.lock.*`，并兼容旧键。
- Resilience4j 统一到 2.4.0。
- 构建基线升级到 Spring Boot 4.1.4、Spring Cloud 2025.1.6、Spring Cloud Alibaba 2025.1.0.0。配套 MyBatis-Plus 3.5.19、Redisson 4.7.0、Knife4j 5.0.0、Spring AI 2.0.4。
- 默认反应堆只构建通用技术模块。Feed 使用 `-Pbusiness`，AI 使用 `-Pai`。
- 限流默认 `mode=redis` + 滑动窗口。
- 网关令牌头改为 `X-InstanceScale-Gateway-Token`，同时接受 `X-Sy-Gateway-Token`。
- `instancescale.tenant.enabled` / `instancescale.datascope.enabled` 默认关闭（显式开启）。
- Feign 全局空值兜底改为 `instancescale.feign.null-fallback.enabled`，默认关闭。
- `@DistributedLock` 仅支持方法级注解。
- 移除 POM 中的私有阿里云 `distributionManagement`。

### Added

- 模板订单支付、发货、确认收货接口，以及当前用户操作日志查询。
- `UtcOffsetDateTimeTypeHandler`：`timestamp` 与 `timestamptz` 列按 UTC 读写，并覆盖默认 `OffsetDateTime` 处理器。
- 模板修改密码接口 `POST /api/user/password`，成功后吊销该用户全部令牌。
- 注册回滚消费者：永久失败时冻结对应用户。
- JDBC 连接初始化设置会话时区为 UTC。
- RocketMQ NameServer 健康检查；模板健康详情默认关闭。
- 登录令牌在 Redis 中改为 SHA-256 存储。
- 框架默认关闭明文 `userNo` 头；限流 Redis 故障默认拒绝。
- 默认安全响应头；Knife4j 支持 Bearer 授权。
- RocketMQ 健康检查可同时探测 Broker。
- 本地消息 FAILED 健康检查；Docker Compose 增加 MinIO。
- MinIO Java SDK 升级到 9.0.4，并显式引入 OkHttp JVM，避免与 OpenTelemetry 的 OkHttp 5 冲突。
- 模板文件上传、下载、退出全部会话，登录会话上限 5。
- 模板手机号和邮箱按 AES 存储，查询走 HMAC。
- 请求体默认限制 1MB；MinIO 健康检查。

### Added

- Compose `nacos` profile 提供三节点 Nacos 集群。模板 `nacos` profile 接入服务发现和配置，`scripts/cluster-smoke.sh` 验证双实例注册、跨实例令牌，以及停掉一个节点后仍可发现。

### Fixed

- `instancescale-trace` 在只有 Servlet Web、没有 `spring-boot-restclient` 时可以启动。RestTemplate / RestClient 透传改到独立自动配置。
- `UtcOffsetDateTimeTypeHandler` 可以读写 PostgreSQL `timestamptz`，不再把该列强制转成 `LocalDateTime`。
- `instancescale-parent` 用固定的 `instancescale.version` 管理内部模块。消费方项目版本与框架版本不同时，不再解析到消费方版本的框架构件。
- Feign 调用经过 Resilience4j 熔断器。OPEN 时不再发起远程调用，异常仍交给重试和 fallback。
- 明文 `userNo` 只在 `instancescale.security.bind-user-no-header=true` 时生效。只配置 `gateway-token` 不会重新信任该请求头。`/admin/**` 使用同一规则。
- `FallbackCache` 在 Redis 健康时先读 Redis，并丢掉过期的本地 L1。
- 本地消息发送失败后的重试写回改为 `SENDING→PENDING` CAS，避免覆盖已经 SENT 或 COMPLETED 的状态。
- `prod` profile 拒绝本地默认数据库、Redis、MinIO 口令和演示字段密钥，并关闭演示账号 `13800000001` 登录。生产检查会在敏感字段迁移之前执行。
- 模板默认 `java -jar` 关闭 Nacos 配置检查，避免接入 Nacos 依赖后本地启动失败。
- Compose 的对象存储镜像改为可匿名拉取的 `pgsty/silo`，并固定版本摘要。Docker Hub 上的 `minio/minio` 已无法拉取，CI 冒烟会在启动依赖时失败。
- CI 的 Windows 任务不再启动 Compose 依赖。GitHub `windows-latest` 的 Docker 引擎只跑 Windows 容器，Linux 依赖镜像会报 `no matching manifest`。运行时冒烟留在 Ubuntu；Windows 继续构建并测试框架和模板。
- `BasePo` 创建字段更新时不再回写，避免 `updateById` 把 `create_time` 偏移 8 小时。
- PostgreSQL JDBC URL 的 `TimeZone=UTC` 在当前驱动下不生效，改为连接初始化 `SET TIME ZONE 'UTC'`，库存更新时间与订单 UTC 对齐。
- 监控后处理器尊重显式 `management.endpoints.web.exposure.include`，生产 `health,info` 不再被强制加上 prometheus。
- 模板默认配置不再写死 `spring.profiles.active=dev`，`java -jar` 可直接本地启动。
- 不支持的 Content-Type 返回 415，而不是 500。
- 查询他人用户改为 404，避免用 403/404 差异枚举用户 ID。
- 注册响应补齐通知开关；空昵称按 NULL 存储。
- CORS 暴露 `Retry-After`，非法 Origin 的普通请求不再直接 403。
- CI smoke 改用 `python3`，并等待 RocketMQ topic 初始化完成。
- 模板 README 改为开箱说明，去掉过期包路径。
- 未登录的受保护接口先返回 401，再做参数校验。
- 空白昵称和邮箱按 NULL 存储；下单必须填写收货地址。
- 冻结账号后已有登录令牌立即失效。
- 操作日志默认脱敏密码字段，且不信任可伪造的代理 IP 头。
- 入站 TraceId 限制字符集和长度；Prometheus 默认不暴露磁盘路径。
- 删除用户会取消待支付订单并回补库存。
- MQ 幂等锁在 Redis 故障时改为失败重试，不再放行消费。
- 操作日志记录请求路径，接口返回 traceId 与客户端 IP。
- 操作日志改用框架 TraceContext，不再依赖未挂载的 SkyWalking toolkit。
- 上传对象名增加随机前缀，避免同名覆盖。
- 登录只接受 `Authorization: Bearer`。
- MQ 幂等在 Redis 故障时读写都失败重试。
- 本地文件地址改为 `local://`，不再返回磁盘绝对路径。
- 无 Content-Length 的超大请求体也会按上限拒绝。
- MinIO 桶关闭匿名下载；模板下载校验上传者。
- 注销用户会清空手机号和邮箱；迁移覆盖已删除行。
- `/metrics/json` 与 `/actuator/feignstats` 默认仅本机可访问。
- 分页页码小于 1、每页小于 1 或每页超过 200 改为 400。
- `/actuator/prometheus` 默认只接受本机和内网来源；监控模块未显式配置时不再默认暴露 `/actuator/metrics`。
- 上传校验要求声明的 Content-Type 与扩展名一致；`uploadHtmlFile` / `uploadImgFile` 走同一套白名单。
- 模板敏感字段 HMAC 改为使用解码后的密钥字节，启动时重算旧哈希。
- Compose 依赖端口绑定 `127.0.0.1`，MinIO 镜像固定到当前摘要。
- 缺少参数、类型不匹配和校验失败统一返回 `INVALID_PARAMETER`。
- 商品、订单、用户 ID 小于 1 改为 400。
- 用户密文字段唯一性只保留哈希索引；自动创建的 MinIO 桶会清掉匿名策略。
- 下单商品 ID 小于 1 改为 400；文件上传默认上限改为 5MB。
- 模板上传校验声明的 Content-Type 与扩展名一致；Knife4j 文档包含文件上传下载。
- 商品名称查询超过 256 个字符改为 400；改密原密码限制 64 个字符。
- MinIO / 本地上传目录按 UTC 日期分目录；生产健康检查不再列出组件名。
- 方法不允许、请求体过大、不支持的媒体类型改为稳定错误码。
- 模板和 CI 打包改为 `clean package`，避免嵌套旧 jar。
- 模板 `prod` profile 拒绝本地演示字段密钥；`.env.example` 改为占位并给出 `openssl rand -base64 32`。
- 补齐 `instancescale-parent` README，统一 cache 模块说明文件名为 `README.md`。
- `up.ps1` / `up.sh` 会等待 MinIO 与 RocketMQ 初始化完成。
- 文件归属过期或非本人下载返回“文件不存在或无权访问”；成功下载会刷新归属 TTL。
- 操作日志把 IPv6 回环地址规范成 `127.0.0.1`。
- 取消订单改为状态 CAS，避免并发取消重复回补库存。
- Knife4j Feign 分组按包扫描，文档包含 `/feign/**`。
- 本地消息消费确认在状态切换窗口内重试，避免首次消费被误判失败。
- 模板新增取消待支付订单并回补库存。
- Feign 成功日志改为 DEBUG；统计服务名优先使用 `@FeignClient.name`。
- 模板 Feign 客户端补上本地 URL，并提供 `/api/user/peer` 自调用示例。
- 注册成功直接返回登录令牌；注册接口增加限流；密码要求同时包含字母和数字。
- 商品库存扣到 0 时标记售罄。
- 商品和订单时间统一返回带时区的 ISO-8601。
- 限流超限改为统一 `ApiResult` 与 HTTP 429，不再回传内部 key，也不再被兜底成 500。
- 模板默认 OpenAPI 只包含 `/api/**`；`/swagger-ui.html` 直接进入 `/doc.html`。
- 关闭明文身份头时，同时忽略可伪造的手机号、邮箱、昵称和 `token_id`。
- 删除用户会吊销该用户全部登录令牌；修改昵称会做唯一校验。
- Feign 统计端点改为 `feignstats` 且默认只读，避免匿名重置熔断器。
- 模板补齐登录/退出，访问令牌写入 Redis；默认不再信任明文 `userNo` 请求头。
- `/feign/user` 只返回当前登录用户，未登录不能拉取全站用户资料。
- 未匹配接口返回 HTTP 404 与 `RESOURCE_NOT_FOUND`，不再伪装成系统异常。
- Knife4j/SpringDoc 使用的 `swagger-annotations-jakarta` 升到 2.2.38，修复 `/v3/api-docs` 的 `Schema.$dynamicRef()` 错误。
- MQ 热路径日志降到 DEBUG；同步发送成功日志补上字段分隔。
- 分页查询把 `pageSize` 限制在 200 以内。
- 下单防重按当前用户+商品，窗口 3 秒；重复注册直接返回手机号已注册。
- 业务异常按错误码返回 401/403/404/429/400，系统异常返回 500。
- Feign 统计端点改为自动配置注册；Knife4j 文档入口统一到 `/doc.html`。
- 模板登录接口增加限流；删除用户会吊销当前令牌。

- 分页响应补齐 `startIndex` / `endIndex`。
- 本地消息在事务提交后立即中继，并预创建模板 Topic，缩短开箱消费延迟。
- 开发环境不再把密码哈希打进 Mapper SQL 日志。
- 模板雪花 ID 的 worker/datacenter 改为环境变量，避免多实例随机碰撞。
- Redis 消费幂等 Lua 参数顺序与返回值反了，导致首次投递被当成“正在消费”。
- 本地消息中继成功后不再把已 `COMPLETED` 的行回写成 `SENT`；消费确认可从 `SENDING`/`SENT` 落到 `COMPLETED`。
- 本地 `@AutoJob` 改为单例就绪后扫描，避免 BeanPostProcessor 启动告警。
- `instancescale.rocketmq.consumer-group-suffix` 绑定进 `RocketMQProperties`。
- Feign 启动时排除引用 Boot 3 类型的 Cloud Resilience4j 自动配置。
- 模板用户/订单接口要求登录，订单只返回当前用户数据；注册必须提供密码。
- 模板注册补齐 `userNo`；下单读取商品、扣库存并写入金额快照；查询缺失记录返回业务错误。
- 扣库存条件改为 `stock >= quantity`，最后一件可以售出。
- `DataScopeInnerInterceptor` 实现 MyBatis-Plus `InnerInterceptor` 并自动挂载。
- 租户默认 Provider 支持 `@IgnoreTenant`（`ThreadLocalTenantIdProvider`）。
- 本地消息中继注释与 `claimForSend` 默认 false 行为对齐；空 pending 不再刷 info 日志。
- `AesUtil` 接受 `generateKey()` 的 Base64 密钥；带填充的 128 位 Base64 不再被误当成 24 字节 UTF-8 密钥。
- `FallbackCache.putIfAbsent` 先写 Redis，L1 不再覆盖共享层已有值。
- Redis 固定窗口限流读取 `fail-open`；MinIO 删除失败向上抛出，非法 URL 拒绝。
- RocketMQ 发送重试调度器始终由容器关闭，并限定 Bean 名称避免误注入。
- 业务异常按 warn 记录；参数校验返回插值后的消息；生产线程池改为显式 `ScheduledThreadPoolExecutor`。

### Added

- 核心模块失败路径单测：加解密、重试/降级、参数校验、全局异常、Redis 限流故障、Feign 重试与空值兜底、缓存降级、MinIO 删除、RocketMQ 发送分类。
- [UPGRADE.md](UPGRADE.md)：当前基线 Spring Boot 4.1.4 + Spring Cloud 2025.1.6；记录 3.4.13 迁移与回归结果。

### Security

- 生产环境必须配置 `instancescale.security.gateway-token`。空值会关闭网关校验，仅适合本地开发。
