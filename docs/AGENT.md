# Agent 架构说明

四个模块把「进程内工具路由」「跨进程任务」和「远端 MCP 工具」接在同一套 Skill / `ToolCallback` 概念上。版本都是 `1.0-SNAPSHOT`。这里没有压测数字，下文也不写 QPS。

```mermaid
flowchart LR
  user[用户] --> gw[instancescale-ai-gateway]
  gw --> orch[OrchestratorAgent]
  orch --> reg[AgentRegistry]
  reg --> card["GET /.well-known/agent.json"]
  orch --> rpc["POST / tasks/send"]
  rpc --> a2a[instancescale-ai-a2a-starter]
  a2a --> handler[SkillHandler]
  handler --> exec[TwoStageAgentExecutor]
  exec --> router[ChatRouter]
  router --> catalog[SkillCatalog]
  exec --> providers[SkillProviderRegistry]
  providers --> local[本地 ToolCallbackProvider]
  providers --> mcp[instancescale-mcp-client]
  mcp --> tool[ToolCallback]
```

阅读顺序：本页看清边界，再看各模块 README 里的包结构和最小用法。

| 模块 | 角色 | 状态 |
|------|------|------|
| [instancescale-ai-skill](../instancescale-ai-skill/README.md) | 进程内 Skill 目录、两阶段路由与执行 | 快照 |
| [instancescale-ai-a2a-starter](../instancescale-ai-a2a-starter/README.md) | 下游 Agent：Agent Card + JSON-RPC 任务 | 快照 |
| [instancescale-ai-gateway](../instancescale-ai-gateway/README.md) | 编排入口：拉 Card、选下游、转发任务 | 快照 |
| [instancescale-mcp-client](../instancescale-mcp-client/README.md) | STDIO / SSE / Streamable HTTP → `ToolCallback` | 快照 |

网关和下游 Agent 按两个进程来用。它们各自声明了一个 `RestTemplate`，并且都是「容器里还没有 `RestTemplate` 才创建」。放进同一个 Spring 容器时，后启动的那份超时配置会被跳过。

## 1. Skill 目录、ChatRouter、TwoStageAgentExecutor

`instancescale-ai-skill` 解决的是**一个 Agent 进程里**该把哪些工具交给模型，而不是把请求转发到另一台机器。

阶段 1，`ChatRouter.route`：

1. `SkillCatalog.listAll()` 取出已注册 Skill（id、名称、描述、工具名）。
2. 用**不带 Memory** 的路由 `ChatClient` 做一次决策。提示词要求只返回 JSON：`{"skillIds":[...],"reason":"..."}`。
3. 解析失败或没有命中时返回空列表，不把异常抛给调用方。

阶段 2，`TwoStageAgentExecutor`（Claude/Codex 风格）：

1. 用同一轮 `skillIds` 加载 `ToolCallback`，并**始终合并** `AgentControlToolProvider`（`writePlan` / `searchSkills`）。
2. 挂载 `BoundedToolCallAdvisor`：强制 `maxToolRounds`（默认 8），避免无限 tool loop。
3. 主入口 `execute(ChatRequest)` 返回 `AgentTurn`（文本、轮次、截断、计划、反思、toolSpans）；截断后可再做一次无工具反思。`executeStream` 按 `route` → `tool-call`/`tool-result` → `text-delta` → `done` 推送（业务侧 `/api/agent/chat/stream` SSE）。
4. `ChatRouter.routeDetailed` 只接受 `SkillCatalog` 内 id，幻觉 id 进 `rejectedSkillIds`；路由 catalog **渐进披露**（只暴露 skillId + 一句话，不塞全量 tool schema）；`TracingToolCallingManager` 记录每工具 name/ok/latency。
5. `ChatRequest.depth` + `maxAgentDepth` 限制 `runSubagent` 嵌套；工具统一返回 `ToolResult{ok,data,error}`。
6. `useMemory=true` 时用执行期 `ChatClient`，`conversationId` → `ChatMemory`（业务侧可 Redis 持久化）。

目录本身不调用模型。本地 Skill 来自容器里的 `ToolCallbackProvider`，id 优先读 `@ToolDefinition`，否则从类名去掉 `ToolProvider` / `Tool` 后缀（`ProductToolProvider` → `product`）。MCP Skill 来自 `McpContributor.listAllSkills()`，id 与 `mcpId` 相同。`MetaToolProvider`（id=`MetaTool`）用来回答「系统里有哪些工具」。

`ChatClientRegistry` 是留给业务工程的 SPI。自动配置在容器里没有这个 Bean 时，不会创建 `ChatRouter` 和 `TwoStageAgentExecutor`。

`SkillCatalog` 在根容器的 `ContextRefreshedEvent` 上初始化一次；有 parent 的子容器会跳过。事件发生前调用 `route`，目录是空的，路由结果也是空的。

## 2. A2A Agent Card 与任务路由

`instancescale-ai-a2a-starter` 是下游 Agent 的服务端，不是网关。

发现：`GET /.well-known/agent.json` 由 `AgentCardController` 返回 `AgentCard`。`skills[]` 来自所有 `SkillHandler` Bean 的 `skillId()` / `skillName()` / `skillDescription()`。

执行：`POST /` 收 JSON-RPC 2.0。

| method | 行为 |
|--------|------|
| `tasks/send` | 先落 `SUBMITTED`，按 `params.skillId` 找 `SkillHandler`，在 `a2aTaskExecutor` 里执行 |
| `tasks/get` | 按任务 id 读仓库 |
| `tasks/cancel` | 把已存储的任务标成 `CANCELED` |

状态机是 `SUBMITTED → WORKING → COMPLETED`，失败或超时是 `FAILED`，取消是 `CANCELED`。默认仓库是 `InMemoryTaskRepository`，条目 10 分钟后清理。未知 skill 会把任务写成 `FAILED`，并返回 JSON-RPC `-32602`。执行超过 `instancescale.ai.a2a.task-timeout`（默认 120 秒）时，响应里的任务是 `FAILED`，`metadata.timeout=true`。

需要知道的限制：

- HTTP 线程会 `future.get` 到超时为止。线程池只是避免 Skill 逻辑和 Tomcat 线程绑死，请求本身仍是同步等待。
- 线程池是 core 0 / max 8 / `SynchronousQueue` / 默认 `AbortPolicy`。8 个任务都在跑时，新的 `tasks/send` 会变成 `-32603`。
- `tasks/cancel` 只改仓库里的状态，不会中断已经在跑的 `SkillHandler`。
- `sessionId` 是 `Long`。数字字符串可以解析；UUID 这类非数字会当成空会话，而不会把整个请求打成内部错误。
- 历史消息认 `messageType` + `text`（`user` / `assistant` / `system` / `tool`，大小写不敏感）。Spring AI 序列化出来的 `USER` 会落到 `user`。

自动配置会 `@Import` 两个 Controller。业务应用只要依赖本模块并提供 `SkillHandler`，不必再扫描 `com.instancescale.a2a`。

## 3. Gateway 编排

`instancescale-ai-gateway` 是编排进程，也是一个可启动的 Spring Boot 应用（`AIGatewayApplication`）。它**不依赖** `instancescale-ai-a2a-starter`，自己带了一个基于 `Map` 的 `A2aClient`。两边要对齐的契约是：`tasks/send`、`messageType`+`text`、`sessionId` 为数字或空。

启动时 `AgentRegistrar` 读取 `instancescale.ai.gateway.agents[].url`，对每个 URL `GET {url}/.well-known/agent.json`，用 Card 里的 `name` 放进进程内 `AgentRegistry`。配置项里的 `name` 不参与注册。静态 URL 仍然可用。

Nacos 发现默认关闭。打开后：

- 下游设置 `instancescale.ai.a2a.nacos.enabled=true`，应用就绪后把 Agent 注册成临时实例。服务名默认是 Agent 名称，metadata 带 Card 的 `url`。心跳由 nacos-client 维持，进程退出时注销。
- 网关设置 `instancescale.ai.gateway.nacos.enabled=true` 和 `instancescale.ai.gateway.nacos.services`，订阅这些服务。健康实例写入 `AgentRegistry`；实例下线或心跳丢失后从注册表移除。拉 Card 失败只记日志，等下一次变更再试。
- `instancescale-ai-skill` 仍是进程内目录，不注册到 Nacos。
- MCP 的 HTTP 连接可以不写 `url`，改写 `nacos-service`，并打开 `instancescale.mcp.client.nacos.enabled`。

`POST` 不经过网关。用户入口是 `GET /api/gateway/ask?request=`：

1. `AgentRegistry.buildAgentsSummary()` 把名称、URL、描述、skills 拼成文本。
2. `OrchestratorAgent` 让 `ChatClient` 只返回 JSON：`agentName`、`skillId`、`reason`。紧凑 JSON 和 markdown 代码块都可以解析。
3. 命中后 `A2aClient.sendTask` 调下游 `POST {url}/`。`sessionId` 留空。
4. 结果优先读 `statusMessage.text` / `content`，其次读 A2A `parts[].text`。

没有合适 Agent、JSON 解析失败、或 Card 名称对不上时，直接返回说明文字，不再发下游请求。Card 缺少 `name` 时注册会失败，避免用 `null` 当 key。

编排模型需要容器里有 `ChatClient.Builder`（通常来自 `spring-ai-starter-model-openai`）。没有这个 Bean 时，网关上下文起不来。

## 4. MCP：多种传输变成 ToolCallback

`instancescale-mcp-client` 在启动时为 `instancescale.mcp.client.connections` 里每个启用的连接建一个同步 MCP 客户端：

| `transport` | 实现 | 必填 |
|-------------|------|------|
| `STDIO` | 子进程 stdin/stdout | `command` |
| `SSE` | HTTP SSE | `url` |
| `STREAMABLE_HTTP` | HTTP 流式，默认 | `url` |

`McpClientManager` 调 `initialize()`。单个连接失败只记日志，不挡住其他连接。禁用的连接不会创建客户端。

`McpRegistrar` 对**已经初始化成功**的连接 `listTools()`，写入 `McpToolRegistry`：

- 元数据 `Mcp`：id 默认是 `mcp:{connectionName}`，可用 `mcp-id-prefix` 改。
- `McpProvider` 把 `McpSyncClient` 包成 Spring AI 的 `SyncMcpToolCallbackProvider`，`getToolCallbacks()` 就是给模型调用的工具。
- STDIO 记为 `McpSource.LOCAL`，SSE / Streamable HTTP 记为 `EXTERNAL`。

`DefaultMcpContributor` 实现 `McpContributor`。`instancescale-ai-skill` 用它把 MCP 工具登记进 `SkillCatalog` 和 `SkillProviderRegistry`。路由阶段只看见 id 和描述；执行阶段才按命中的 id 取出 `ToolCallback`。当前只实现了同步客户端（`type=SYNC`）。

## 不在这套代码里的东西

- Nacos 发现默认关闭；打开后也只覆盖 A2A 注册、网关订阅和 MCP HTTP 地址解析。
- 没有持久化任务、没有取消正在执行的线程、没有推送和流式 A2A（Card 上这两项默认是 false）。
- 没有可引用的吞吐或延迟数据。
- Gateway 的路由和 Skill 的路由是两次独立的模型调用：前者选下游 Agent，后者在该 Agent 进程内选工具。
