# instancescale-ai-gateway

编排进程：启动时按配置的 URL 拉取下游 Agent Card，请求到来时让模型选择 `agentName` + `skillId`，再发 `tasks/send`。状态：**快照**（`1.0-SNAPSHOT`）。

总览见 [docs/AGENT.md](../docs/AGENT.md)。注册表是进程内的 `ConcurrentHashMap`。静态 URL 在启动时拉取；打开 Nacos 后还会订阅下游服务，实例下线后从注册表移除。默认不连接 Nacos。

## 包结构

```
com.instancescale.a2a.client
├── AIGatewayApplication.java
├── client/       OrchestratorAgent、A2aClient
├── config/       GatewayAutoConfiguration、GatewayProperties
├── controller/   GatewayController（GET /api/gateway/ask）
├── registry/     AgentRegistry
└── runner/       AgentRegistrar
```

本模块不依赖 `instancescale-ai-a2a-starter`。下游协议由自己的 `A2aClient` 用 `Map` 发送。`HttpClientConfig` 已废弃，HTTP 客户端在 `GatewayAutoConfiguration` 里创建。

## 关键类

| 类 | 作用 |
|----|------|
| `AgentRegistrar` | 启动时遍历 `instancescale.ai.gateway.agents[].url` |
| `GatewayNacosDiscovery` | 订阅 Nacos 服务，健康实例写入注册表，下线后移除 |
| `AgentRegistry` | 以 Agent Card 的 `name` 为 key |
| `OrchestratorAgent` | 让模型做路由，再调用下游 |
| `A2aClient` | `GET /.well-known/agent.json` 和 JSON-RPC |
| `GatewayController` | `GET /api/gateway/ask?request=` |

自动配置会导入 `GatewayController`。需要容器里已经有 `ChatClient.Builder`，否则 `OrchestratorAgent` 创建失败。

## 最小用法

```yaml
instancescale:
  ai:
    gateway:
      enabled: true
      agents:
        - url: http://localhost:8081
      # nacos:
      #   enabled: true
      #   server-addr: 127.0.0.1:8848
      #   services:
      #     - echo-agent
spring:
  ai:
    openai:
      api-key: ${OPENAI_API_KEY}
```

配置里的 `name` 只是备注。注册键是下游 Card 的 `name`，路由 JSON 也必须返回这个名字。URL 不要带末尾斜杠；客户端会去掉末尾的 `/`，但 Card 里公布的地址最好本身就不带。

```java
String answer = orchestratorAgent.handle("今天北京天气");
```

或：

```text
GET /api/gateway/ask?request=今天北京天气
```

下游历史消息按 `{"messageType":"user","text":"..."}` 发送，`sessionId` 留空。返回文本优先取 `statusMessage.text`。

## 行为说明

- 路由 JSON 可以是紧凑对象，也可以包在 markdown 代码块里。`agentName` 为 null 或解析失败时不调用下游。
- Card 没有 `name` 时，启动注册抛出 `IllegalStateException`。
- 静态 URL 在启动时连不上，注册会失败并中断启动。
- Nacos 发现里，单个实例暂时拉不到 Card 只记日志；实例从 Nacos 消失后会从注册表移除。
- 和下游 Agent 分成两个进程部署。二者都声明了 `RestTemplate`，合在一个容器里时超时配置会互相覆盖。
