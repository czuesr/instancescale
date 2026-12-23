package com.instancescale.a2a.controller;

import com.instancescale.a2a.config.A2aProperties;
import com.instancescale.a2a.constant.AgentConstants;
import com.instancescale.a2a.model.JsonRpcRequest;
import com.instancescale.a2a.model.JsonRpcResponse;
import com.instancescale.a2a.model.Task;
import com.instancescale.a2a.model.TaskState;
import com.instancescale.a2a.repository.TaskRepository;
import com.instancescale.a2a.skill.SkillHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * A2A JSON-RPC 协议入口（tasks/send、tasks/get、tasks/cancel）。
 *
 * <p>本控制器是 A2A 协议的核心端点，处理编排 Agent（Base Agent）发来的任务请求。</p>
 *
 * <p>处理流程：</p>
 * <ul>
 *   <li>tasks/send：解析参数 → 先落 SUBMITTED 状态 → 按 skillId 找到 SkillHandler 异步执行；
 *       执行受 {@link A2aProperties#getTaskTimeout()} 限制，超时按 FAILED 状态落库并返回；</li>
 *   <li>tasks/get：按 taskId 查询任务状态（用于轮询长任务结果）；</li>
 *   <li>tasks/cancel：将任务标记为 CANCELED，终止执行。</li>
 * </ul>
 *
 * <p>AI Agent 通信模式说明：</p>
 * <ul>
 *   <li>本端点实现 A2A 协议的服务端（Provider），编排 Agent 通过 JSON-RPC 调用此处；</li>
 *   <li>消息历史（history）支持多轮对话，包含 UserMessage、AssistantMessage、ToolResponseMessage 等类型；</li>
 *   <li>任务状态机：SUBMITTED → WORKING → COMPLETED/FAILED/CANCELED；</li>
 *   <li>异步执行机制：SkillHandler 在独立线程池中执行，配合 CompletableFuture 超时控制。</li>
 * </ul>
 *
 * <p>JSON-RPC 错误码约定：</p>
 * <ul>
 *   <li>-32601：Method not found（方法不存在）；</li>
 *   <li>-32602：Invalid params（参数错误，如未知 skillId、taskId 不存在）；</li>
 *   <li>-32603：Internal error（内部异常，如 Skill 执行失败）。</li>
 * </ul>
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class A2aController {

    private final List<SkillHandler> skillHandlers;
    private final TaskRepository taskRepository;
    private final ExecutorService a2aTaskExecutor;
    private final A2aProperties a2aProperties;

    /**
     * JSON-RPC 协议统一入口。根据 method 字段路由到对应的处理逻辑。
     * 所有 A2A 通信均通过 POST / 发送 JSON-RPC 请求完成。
     */
    @PostMapping("/")
    public JsonRpcResponse handle(@RequestBody JsonRpcRequest request) {
        String method = request.method();
        if (AgentConstants.TASKS_SEND.equals(method)) {
            return handleTaskSend(request);
        }
        if (AgentConstants.TASKS_GET.equals(method)) {
            return handleTaskGet(request);
        }
        if (AgentConstants.TASKS_CANCEL.equals(method)) {
            return handleTaskCancel(request);
        }
        return JsonRpcResponse.error(-32601, "Method not found: " + method, request.id());
    }

    /**
     * 处理 tasks/send：A2A 协议中最核心的方法。
     *
     * <p>流程：解析参数 → 落库 SUBMITTED → 按 skillId 路由到 SkillHandler → 异步执行 → 超时控制 → 落库结果</p>
     *
     * <p>关键设计：</p>
     * <ul>
     *   <li>先落 SUBMITTED 状态再执行，确保 tasks/get 能查询到任务；</li>
     *   <li>使用 CompletableFuture.supplyAsync 在独立线程池执行 Skill，避免阻塞 HTTP 线程；</li>
     *   <li>超时后标记为 FAILED 并返回，不阻塞调用方。</li>
     * </ul>
     */
    @SuppressWarnings("unchecked")
    private JsonRpcResponse handleTaskSend(JsonRpcRequest request) {
        try {
            Map<String, Object> params = request.params();
            String taskId = parseTaskId(params);
            Long sessionId = parseLong(params, AgentConstants.SESSION_ID);
            String skillId = (String) params.get(AgentConstants.SKILL_ID);
            List<Message> history = parseMessages((List<Map<String, Object>>) params.get(AgentConstants.HISTORY));

            // 先落库 SUBMITTED 状态，保证 tasks/get 可查
            Task submittedTask = new Task(
                    taskId, sessionId, TaskState.SUBMITTED, null,
                    Instant.now().toString(), history, List.of(), Map.of()
            );
            taskRepository.save(submittedTask);

            // 按 skillId 路由到对应的 SkillHandler
            SkillHandler handler = findSkillHandler(skillId);
            if (handler == null) {
                Task unknownSkill = new Task(
                        taskId, sessionId, TaskState.FAILED,
                        new AssistantMessage("unknown skill: " + skillId),
                        Instant.now().toString(), history, List.of(), Map.of());
                taskRepository.save(unknownSkill);
                return JsonRpcResponse.error(-32602, "unknown skill: " + skillId, request.id());
            }

            // 异步执行 + 超时控制：防止 Skill 内部 LLM 调用长时间阻塞 HTTP 线程
            CompletableFuture<Task> future = CompletableFuture.supplyAsync(
                    () -> handler.handle(taskId, sessionId, history), a2aTaskExecutor);
            try {
                Task completedTask = future.get(a2aProperties.getTaskTimeout().toMillis(), TimeUnit.MILLISECONDS);
                taskRepository.save(completedTask);
                return JsonRpcResponse.success(completedTask, request.id());
            } catch (TimeoutException e) {
                log.warn("[A2A] task 执行超时, taskId={}, skillId={}, timeout={}",
                        taskId, skillId, a2aProperties.getTaskTimeout());
                // 超时标记为 FAILED，附带 timeout 元数据供调用方判断
                Task timedOutTask = new Task(
                        taskId, sessionId, TaskState.FAILED,
                        new AssistantMessage("任务执行超时，请稍后重试"),
                        Instant.now().toString(), history, List.of(), Map.of("timeout", true));
                taskRepository.save(timedOutTask);
                return JsonRpcResponse.success(timedOutTask, request.id());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return JsonRpcResponse.error(-32603, "Internal error: " + e.getMessage(), request.id());
            } catch (ExecutionException e) {
                log.error("[A2A] task 执行异常, taskId={}, skillId={}", taskId, skillId, e.getCause());
                // 执行异常标记为 FAILED，提取根因消息供调用方展示
                Task failedTask = new Task(
                        taskId, sessionId, TaskState.FAILED,
                        new AssistantMessage("任务执行失败: " + rootMessage(e.getCause())),
                        Instant.now().toString(), history, List.of(), Map.of());
                taskRepository.save(failedTask);
                return JsonRpcResponse.success(failedTask, request.id());
            }
        } catch (Exception e) {
            return JsonRpcResponse.error(-32603, "Internal error: " + e.getMessage(), request.id());
        }
    }

    /**
     * 按 skillId()（而非 Bean 名）查找 SkillHandler，保证下游按 skillId 路由的语义稳定。
     * SkillHandler 通过 skillId() 唯一标识自己，编排 Agent 通过此 ID 路由任务。
     */
    private SkillHandler findSkillHandler(String skillId) {
        if (skillId == null) {
            return null;
        }
        for (SkillHandler handler : skillHandlers) {
            if (skillId.equals(handler.skillId())) {
                return handler;
            }
        }
        return null;
    }

    /**
     * 提取异常链的根因消息，避免返回过长的嵌套异常信息。
     */
    private String rootMessage(Throwable t) {
        if (t == null) {
            return "unknown";
        }
        Throwable cur = t;
        while (cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        return cur.getMessage() != null ? cur.getMessage() : cur.toString();
    }

    /**
     * 处理 tasks/get：按 taskId 查询任务当前状态。
     * 编排 Agent 可通过此方法轮询异步任务的执行结果。
     */
    private JsonRpcResponse handleTaskGet(JsonRpcRequest request) {
        String taskId = (String) request.params().get(AgentConstants.TASK_ID);
        Task task = taskRepository.findById(taskId);
        if (task == null) {
            return JsonRpcResponse.error(-32602, "Task not found: " + taskId, request.id());
        }
        return JsonRpcResponse.success(task, request.id());
    }

    /**
     * 处理 tasks/cancel：将任务标记为 CANCELED。
     * 注意：实际 Skill 执行可能仍在后台运行，此方法仅变更状态标记。
     */
    private JsonRpcResponse handleTaskCancel(JsonRpcRequest request) {
        String taskId = (String) request.params().get(AgentConstants.TASK_ID);
        Task task = taskRepository.findById(taskId);
        if (task == null) {
            return JsonRpcResponse.error(-32602, "Task not found: " + taskId, request.id());
        }
        Task canceledTask = new Task(
                task.id(), task.sessionId(), TaskState.CANCELED,
                task.statusMessage(), Instant.now().toString(),
                task.history(), task.artifacts(), task.metadata()
        );
        taskRepository.save(canceledTask);
        return JsonRpcResponse.success(canceledTask, request.id());
    }

    /**
     * 解析 JSON-RPC 历史消息列表为 Spring AI Message 对象。
     * 支持 user/assistant/system/tool 四种消息类型，用于多轮对话上下文传递。
     */
    @SuppressWarnings("unchecked")
    private static List<Message> parseMessages(List<Map<String, Object>> raw) {
        if (raw == null) return List.of();
        List<Message> result = new ArrayList<>(raw.size());
        for (Map<String, Object> map : raw) {
            Object rawType = map.get("messageType");
            String messageType = rawType == null ? "user" : String.valueOf(rawType).toLowerCase(java.util.Locale.ROOT);
            String text = (String) map.get("text");
            if (text == null) text = "";
            result.add(switch (messageType) {
                case "user" -> new UserMessage(text);
                case "assistant" -> new AssistantMessage(text);
                case "system" -> new SystemMessage(text);
                case "tool" -> {
                    List<Map<String, String>> rawResponses = (List<Map<String, String>>) map.get("responses");
                    List<ToolResponseMessage.ToolResponse> responses = new ArrayList<>();
                    if (rawResponses != null) {
                        for (Map<String, String> r : rawResponses) {
                            responses.add(new ToolResponseMessage.ToolResponse(
                                    r.get("id"), r.get("name"), r.get("responseData")));
                        }
                    }
                    yield ToolResponseMessage.builder().responses(responses).build();
                }
                default -> new UserMessage(text);
            });
        }
        return result;
    }

    /**
     * 解析 taskId：若调用方未提供则自动生成 UUID。
     */
    private String parseTaskId(Map<String, Object> params) {
        Object id = params.get(AgentConstants.TASK_ID);
        if (id instanceof String) {
            return (String) id;
        }
        return UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * 通用 Long 解析：支持 Number 和 String 两种入参格式。
     */
    private Long parseLong(Map<String, Object> params, String key) {
        Object value = params.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            try {
                return Long.valueOf(text.trim());
            } catch (NumberFormatException ex) {
                log.warn("[A2A] {} 不是数字，按空值处理: {}", key, text);
                return null;
            }
        }
        return null;
    }
}
