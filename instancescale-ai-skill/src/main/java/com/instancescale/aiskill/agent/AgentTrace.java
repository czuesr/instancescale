package com.instancescale.aiskill.agent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 单次 Agent 回合可观测轨迹（计划、工具 span、路由拒绝、截断/反思）。
 */
public class AgentTrace {

    private final List<String> plan = new CopyOnWriteArrayList<>();
    private final List<ToolRound> toolRounds = new CopyOnWriteArrayList<>();
    private final List<ToolSpan> toolSpans = new CopyOnWriteArrayList<>();
    private final List<String> rejectedSkillIds = new CopyOnWriteArrayList<>();
    private volatile String truncateReason;
    private volatile boolean reflected;

    public void setPlan(List<String> steps) {
        plan.clear();
        if (steps != null) {
            plan.addAll(steps);
        }
    }

    public void addToolRound(int round, String summary) {
        toolRounds.add(new ToolRound(round, summary));
    }

    public void addToolSpan(ToolSpan span) {
        if (span != null) {
            toolSpans.add(span);
        }
    }

    public void setRejectedSkillIds(List<String> rejected) {
        rejectedSkillIds.clear();
        if (rejected != null) {
            rejectedSkillIds.addAll(rejected);
        }
    }

    public void markTruncated(String reason) {
        this.truncateReason = reason;
    }

    public void markReflected() {
        this.reflected = true;
    }

    public List<String> getPlan() {
        return Collections.unmodifiableList(new ArrayList<>(plan));
    }

    public List<ToolRound> getToolRounds() {
        return Collections.unmodifiableList(new ArrayList<>(toolRounds));
    }

    public List<ToolSpan> getToolSpans() {
        return Collections.unmodifiableList(new ArrayList<>(toolSpans));
    }

    public List<String> getRejectedSkillIds() {
        return Collections.unmodifiableList(new ArrayList<>(rejectedSkillIds));
    }

    /** 有工具 span 时按 span 的 distinct round 计数，否则退回 toolRounds.size() */
    public int effectiveToolRounds() {
        if (!toolSpans.isEmpty()) {
            Set<Integer> rounds = new LinkedHashSet<>();
            for (ToolSpan span : toolSpans) {
                rounds.add(span.round());
            }
            return rounds.size();
        }
        return toolRounds.size();
    }

    public String getTruncateReason() {
        return truncateReason;
    }

    public boolean isReflected() {
        return reflected;
    }

    public record ToolRound(int round, String summary) {}

    /**
     * 单次工具调用观测（对标 Claude/Codex turn log）。
     */
    public record ToolSpan(int round, String toolName, boolean ok, String error, long latencyMs) {}
}
