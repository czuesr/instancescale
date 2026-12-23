package com.instancescale.aiskill.agent;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * Agent 执行请求（对标 Claude/Codex：会话、深度、轮次上限、技能提示）。
 */
@Data
@Builder
public class ChatRequest {

    private String userMessage;
    private String modelName;

    @Builder.Default
    private boolean useMemory = false;

    private String conversationId;

    /** 子 Agent 嵌套深度；≥ maxAgentDepth 时拒绝再开子任务 */
    @Builder.Default
    private int depth = 0;

    /** 覆盖全局 maxToolRounds；null 用配置 */
    private Integer maxToolRounds;

    /** 路由提示：跳过/辅助 ChatRouter */
    private List<String> skillHints;

    /** 达到轮次上限后是否再做一次无工具反思作答 */
    @Builder.Default
    private boolean reflectOnTruncate = true;
}
