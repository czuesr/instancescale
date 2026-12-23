package com.instancescale.a2a.skill;

import com.instancescale.a2a.model.Task;
import org.springframework.ai.chat.messages.Message;

import java.util.List;

/**
 * A2A Skill 处理器：下游 Agent 能力单元。
 *
 * <p>实现方需提供 {@link #skillId()} 唯一编码，并实现 {@link #handle(String, Long, List)}。
 * 其余方法为元信息默认值，用于生成 Agent Card 的 skills 清单。</p>
 *
 * <p>在 A2A 协议中的角色：</p>
 * <ul>
 *   <li>每个 SkillHandler 代表下游 Agent 的一个具体能力（如"查询天气"、"生成报告"）；</li>
 *   <li>编排 Agent 通过 Agent Card 发现本 Agent 的 Skill 列表，按 skillId 路由任务；</li>
 *   <li>handle() 方法在 A2aController 的异步线程池中执行，接收完整的对话历史作为上下文；</li>
 *   <li>返回的 Task 包含执行结果（COMPLETED）或错误信息（FAILED）。</li>
 * </ul>
 *
 * <p>与 MCP 的关系：SkillHandler 是本地（LOCAL）能力的实现，MCP 远程能力由 McpToolRegistry 管理。
 * 两者通过 SkillProviderRegistry 统一注册，对上层路由透明。</p>
 */
public interface SkillHandler {

    /**
     * 技能唯一编码（下游按此编码路由）。
     */
    String skillId();

    /**
     * 执行技能，返回任务结果。
     *
     * @param taskId   任务ID（多轮对话贯穿复用）
     * @param sessionId 会话ID
     * @param history  上下文消息历史
     * @return 执行结果 Task（COMPLETED/FAILED 等状态）
     */
    Task handle(String taskId, Long sessionId, List<Message> history);

    default String skillName() {
        return skillId();
    }

    default String skillDescription() {
        return skillId();
    }

    default List<String> skillTags() {
        return List.of();
    }

    default List<String> skillExamples() {
        return List.of();
    }

    default List<String> skillInputModes() {
        return List.of("text");
    }

    default List<String> skillOutputModes() {
        return List.of("text", "data");
    }
}