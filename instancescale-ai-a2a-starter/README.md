# instancescale-ai-a2a-starter

下游 Agent 的 A2A 服务端：用 Agent Card 公布能力，用 JSON-RPC 接收 `tasks/send`、`tasks/get`、`tasks/cancel`，再按 `skillId` 交给 `SkillHandler`。状态：**快照**（`1.0-SNAPSHOT`）。

总览见 [docs/AGENT.md](../docs/AGENT.md)。本模块不是编排网关。

## 包结构

```
com.instancescale.a2a
├── config/       A2aAutoConfiguration、A2aProperties（instancescale.ai.a2a）
├── constant/     AgentConstants
├── controller/   AgentCardController、A2aController
├── http/         A2aHttpClient、A2aAgentCardClient（给编排侧调用下游）
├── model/        AgentCard、Task、TaskState、JsonRpcRequest/Response
├── repository/   TaskRepository、InMemoryTaskRepository
└── skill/        SkillHandler
```

## 关键类

| 类 | 作用 |
|----|------|
| `AgentCardController` | `GET /.well-known/agent.json` |
| `A2aController` | `POST /`，按 method 分发任务 |
| `SkillHandler` | 一个 skillId 对应一段执行逻辑 |
| `InMemoryTaskRepository` | 默认仓库，10 分钟 TTL |
| `A2aAgentCardClient` | 强类型的下游调用客户端，供别的进程使用 |

自动配置会导入两个 Controller。应用不必扫描 `com.instancescale.a2a`。已有同类型 Bean 时，默认的 `TaskRepository`、`RestTemplate`、`A2aHttpClient` 会让位。

## 最小用法

```yaml
instancescale:
  ai:
    a2a:
      enabled: true
      name: echo-agent
      url: http://localhost:8081
      task-timeout: 120s
      # nacos:
      #   enabled: true
      #   server-addr: 127.0.0.1:8848
```

```java
@Component
public class EchoSkill implements SkillHandler {
    @Override
    public String skillId() { return "echo"; }

    @Override
    public Task handle(String taskId, Long sessionId, List<Message> history) {
        return new Task(taskId, sessionId, TaskState.COMPLETED,
                new AssistantMessage("ok"), Instant.now().toString(),
                history, List.of(), Map.of());
    }
}
```

```json
{ "jsonrpc": "2.0", "id": "1", "method": "tasks/send",
  "params": { "id": "t1", "sessionId": 42, "skillId": "echo",
    "history": [ { "messageType": "user", "text": "hello" } ] } }
```

`sessionId` 是数字。历史消息使用 `messageType` 和 `text`。

## 行为说明

- 未知 method 返回 `-32601`，未知 skill 或找不到任务返回 `-32602`。
- 超时后任务状态是 `FAILED`，`metadata.timeout=true`。调用线程会一直等到超时。
- `tasks/cancel` 只更新状态，不中断正在执行的 Handler。
- 默认线程池最多 8 个并发任务，队列为 `SynchronousQueue`，满了会拒绝并返回 `-32603`。
- 默认任务只在内存里。多实例或重启后，`tasks/get` 看不到别的进程写过的任务。
- Nacos 注册默认关闭。打开 `instancescale.ai.a2a.nacos.enabled` 后，应用就绪时注册临时实例，退出时注销。
