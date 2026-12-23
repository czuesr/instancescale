package com.instancescale.aiskill.agent;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * Agent SSE 事件：route / tool-call / tool-result / text-delta / done / error。
 */
@Data
@Builder
public class AgentStreamEvent {

    public enum Type {
        ROUTE,
        TOOL_CALL,
        TOOL_RESULT,
        TEXT_DELTA,
        DONE,
        ERROR
    }

    private Type type;
    private String sessionId;
    private List<String> skillIds;
    private List<String> rejectedSkillIds;
    private String toolName;
    private Boolean ok;
    private Long latencyMs;
    private String delta;
    private String text;
    private Integer toolRounds;
    private Boolean truncated;
    private Boolean reflected;
    private List<Map<String, Object>> toolSpans;
    private String error;
}
