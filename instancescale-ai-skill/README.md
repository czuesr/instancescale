# instancescale-ai-skill

进程内的 Skill 目录和两阶段 Agent 执行：先用一次无记忆的模型调用选出 `skillId`，再只加载这些 Skill 的 `ToolCallback`。状态：**快照**（`1.0-SNAPSHOT`）。

总览见 [docs/AGENT.md](../docs/AGENT.md)。

## 包结构

```
com.instancescale.aiskill
├── agent/        ChatRouter、TwoStageAgentExecutor、ChatRequest
├── annotation/   @ToolDefinition
├── config/       AiSkillAutoConfiguration、AiSkillProperties（instancescale.ai.skill）
├── core/         Skill、SkillCatalog、SkillProviderRegistry、SkillIdResolver
├── spi/          ChatClientRegistry（由业务工程实现）
└── tools/        MetaToolProvider
```

依赖 `instancescale-mcp-client`。MCP 没配连接时，目录里只有本地 Skill。

## 关键类

| 类 | 作用 |
|----|------|
| `SkillCatalog` | 根容器刷新后登记本地 `ToolCallbackProvider` 和 MCP Skill |
| `ChatRouter` | 阶段 1：根据目录选出 `skillIds` |
| `SkillProviderRegistry` | 按 `skillId` 取出 `ToolCallback[]` |
| `TwoStageAgentExecutor` | 阶段 2：组装带工具的 `ChatClient` 请求 |
| `ChatClientRegistry` | 业务侧提供路由用和执行用的 `ChatClient` |
| `MetaToolProvider` | skillId=`MetaTool`，回答「有哪些工具」 |

`instancescale.ai.skill.enabled=false` 时整段自动配置不加载。没有 `ChatClientRegistry` Bean 时，只注册目录和元数据工具，不注册路由器。

## 最小用法

```java
@com.instancescale.aiskill.annotation.ToolDefinition(id = "weather", name = "天气", description = "查询城市天气")
@Component
public class WeatherToolProvider implements ToolCallbackProvider {

    @Tool(description = "查询城市天气")
    public String getWeather(String city) {
        return city;
    }

    @Override
    public ToolCallback[] getToolCallbacks() {
        return ToolCallbacks.from(this);
    }
}
```

```java
ChatRequest request = ChatRequest.builder()
        .userMessage("北京今天天气")
        .useMemory(true)
        .conversationId("c-1")
        .build();
String answer = twoStageAgentExecutor.buildToolChatSpec(request).call().content();
```

```yaml
instancescale:
  ai:
    skill:
      enabled: true
```

业务工程需要自己提供 `ChatClientRegistry`：`getRouter*` 不要挂对话记忆，`getExecutor*` 可以挂。模型客户端来自 Spring AI，本模块不创建 `ChatModel`。

## 行为说明

- 路由结果不是合法 JSON，或 `skillIds` 为空时，执行阶段退回普通对话，不挂工具。
- 类名 `ProductToolProvider` 在没有 `@ToolDefinition.id` 时会登记为 `product`。
- 子容器上的 `ContextRefreshedEvent` 不会重复登记。
