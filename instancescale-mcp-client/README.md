# instancescale-mcp-client

把 MCP Server 接成 Spring AI `ToolCallback`。支持 STDIO、SSE、Streamable HTTP 三种传输，当前只有同步客户端。状态：**快照**（`1.0-SNAPSHOT`）。

总览见 [docs/AGENT.md](../docs/AGENT.md)。`instancescale-ai-skill` 通过 `McpContributor` 消费本模块，路由时只看元数据，执行时才取工具。

## 包结构

```
com.instancescale.mcp.client
├── config/     McpClientAutoConfiguration、McpClientProperties、McpConnectionProperties
├── core/       Mcp、McpRegistrar、McpToolRegistry、McpProvider
├── spi/        McpContributor、DefaultMcpContributor
└── transport/  McpTransportType、McpClientFactory、McpClientManager、ManagedMcpClient
```

## 关键类

| 类 | 作用 |
|----|------|
| `McpClientFactory` | 按传输类型创建 `McpSyncClient`，缺 `command` / `url` 时直接拒绝 |
| `McpClientManager` | 初始化连接，关闭时 `closeGracefully` |
| `McpRegistrar` | 只登记 `initialized=true` 的连接，并 `listTools()` |
| `McpProvider` | 委托 `SyncMcpToolCallbackProvider` 暴露 `ToolCallback[]` |
| `McpToolRegistry` | `mcpId → 元数据 + ToolCallbackProvider` |
| `DefaultMcpContributor` | 给 skill 模块的 SPI |

Skill id 默认是 `mcp:{connectionName}`。STDIO 的来源是 `LOCAL`，另外两种是 `EXTERNAL`。

## 最小用法

```yaml
instancescale:
  mcp:
    client:
      enabled: true
      request-timeout-seconds: 60
      mcp-id-prefix: "mcp:"
      connections:
        weather:
          name: 天气
          description: 查询天气
          transport: STREAMABLE_HTTP
          url: http://localhost:3000
          endpoint: /mcp/stream
        files:
          transport: STDIO
          command: my-mcp-server
          args: []
```

```java
ToolCallback[] tools = mcpContributor.getToolsBySkillIds(List.of("mcp:weather"));
```

SSE 使用 `url` 和可选的 `sse-endpoint`（默认 `/sse`）。HTTP 头放在 `headers` 下，例如鉴权 token。

HTTP 连接也可以不写 `url`，改用 Nacos 服务名。这需要 classpath 上有 `nacos-client`，并且打开解析开关：

```yaml
instancescale:
  mcp:
    client:
      nacos:
        enabled: true
        server-addr: 127.0.0.1:8848
      connections:
        weather:
          transport: STREAMABLE_HTTP
          nacos-service: weather-mcp
```

## 行为说明

- 某个连接初始化失败会被记日志并跳过，其他连接继续。
- `enabled: false` 的连接不会创建客户端，也不会拉起 STDIO 子进程。
- 工具列表在启动时拉一次。Server 之后新增的工具不会自动出现在目录里，除非重启或自行再调注册逻辑。
- 没有连接配置时，管理器直接返回，不访问网络。
- `nacos-service` 只在 `url` 为空时解析一次。实例 metadata 里有 `url` 就用它，否则用 `http://ip:port`。
