package com.instancescale.aiskill.tools;

import com.instancescale.aiskill.annotation.ToolDefinition;
import com.instancescale.aiskill.core.Skill;
import com.instancescale.aiskill.core.SkillCatalog;
import com.instancescale.aiskill.core.SkillSource;
import com.instancescale.aiskill.tool.ToolResult;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Agent 元控制工具：计划写入 + 技能检索（对标 Claude/Codex 的 plan / discover）。
 * <p>始终挂到执行阶段工具集，不依赖路由命中。</p>
 */
@ToolDefinition(
        id = "agent-control",
        name = "Agent 控制面",
        description = "写入执行计划、检索可用技能。多步任务时先 writePlan 再调业务工具",
        source = SkillSource.LOCAL
)
public class AgentControlToolProvider implements ToolCallbackProvider {

    private final ObjectProvider<SkillCatalog> skillCatalogProvider;
    private final ThreadLocal<List<String>> planHolder = new ThreadLocal<>();

    public AgentControlToolProvider(ObjectProvider<SkillCatalog> skillCatalogProvider) {
        this.skillCatalogProvider = skillCatalogProvider;
    }

    @Tool(description = "写入本回合执行计划（有序列表）。复杂任务先调用本工具再调用业务工具")
    public ToolResult writePlan(@ToolParam(description = "计划步骤，用 | 分隔，如：搜美食|推荐3条|总结") String steps) {
        if (steps == null || steps.isBlank()) {
            return ToolResult.fail("steps 不能为空");
        }
        List<String> plan = Arrays.stream(steps.split("\\|"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
        planHolder.set(plan);
        return ToolResult.ok(plan);
    }

    @Tool(description = "按关键词检索可用 Skill（id/名称/描述），用于发现额外能力")
    public ToolResult searchSkills(@ToolParam(description = "关键词，可空表示列出全部") String query) {
        List<Skill> all = skillCatalogProvider.getObject().listAll();
        String q = query == null ? "" : query.trim().toLowerCase();
        List<String> matched = all.stream()
                .filter(s -> q.isEmpty()
                        || contains(s.getSkillId(), q)
                        || contains(s.getName(), q)
                        || contains(s.getDescription(), q))
                .map(s -> s.getSkillId() + " | " + s.getName() + " | tools=" + String.join(",", s.getToolNames()))
                .collect(Collectors.toList());
        return ToolResult.ok(matched);
    }

    public List<String> consumePlan() {
        List<String> plan = planHolder.get();
        planHolder.remove();
        return plan;
    }

    @Override
    public ToolCallback[] getToolCallbacks() {
        return ToolCallbacks.from(this);
    }

    private static boolean contains(String text, String q) {
        return text != null && text.toLowerCase().contains(q);
    }
}
