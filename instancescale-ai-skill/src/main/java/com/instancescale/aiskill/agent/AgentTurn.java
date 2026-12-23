package com.instancescale.aiskill.agent;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * Agent 一次完整回合的结果（对标 Claude/Codex turn）。
 */
@Data
@Builder
public class AgentTurn {

    private String text;
    private List<String> skillIds;
    private int toolRounds;
    private boolean truncated;
    private boolean reflected;
    private int depth;
    private AgentTrace trace;
}
