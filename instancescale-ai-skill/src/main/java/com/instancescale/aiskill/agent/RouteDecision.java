package com.instancescale.aiskill.agent;

import java.util.List;

/**
 * 路由决策：只保留目录内 skillId，幻觉 id 进 rejected。
 */
public record RouteDecision(
        List<String> acceptedSkillIds,
        List<String> rejectedSkillIds,
        String rawResponse
) {
    public static RouteDecision empty() {
        return new RouteDecision(List.of(), List.of(), null);
    }
}
