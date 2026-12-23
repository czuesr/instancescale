package com.instancescale.aiskill.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI Skill 配置（instancescale.ai.skill.*）——对标 Claude/Codex 的轮次、深度与反思。
 */
@Data
@ConfigurationProperties(prefix = "instancescale.ai.skill")
public class AiSkillProperties {

    private boolean enabled = true;

    /** 单回合最大工具循环轮次（含模型发起 tool_calls 的次数） */
    private int maxToolRounds = 8;

    /** 子 Agent 最大嵌套深度（0=主 Agent） */
    private int maxAgentDepth = 2;

    /** 截断后是否再做一次无工具反思作答 */
    private boolean reflectOnTruncate = true;

    private String routerSystemPrompt = """
        你是 Skill 路由器，根据用户问题从可用 Skill 列表中选择需要的一个或多个 skillId。
        只返回 JSON，不要输出其他内容。
        格式: {"skillIds": ["skillId"], "reason": "选择原因"}
        如果用户询问系统有哪些 tools、多少个 tools、工具列表、列举工具名称时，选择 MetaTool。
        如果没有匹配的 Skill，返回 {"skillIds": [], "reason": "无匹配"}
        """;

    private String executorSystemPrompt = """
        你是高能力业务 Agent（对标 Claude / Codex 风格）：
        1. 复杂任务先调用 writePlan 写出步骤，再按步骤调用业务工具；
        2. 工具返回 JSON {ok,data,error}，ok=false 时换策略或如实说明，禁止编造；
        3. 可用 searchSkills 发现额外技能；不要一次调用无关工具；
        4. 最终用简洁中文回答用户，并引用工具里的真实数据。
        """;
}
