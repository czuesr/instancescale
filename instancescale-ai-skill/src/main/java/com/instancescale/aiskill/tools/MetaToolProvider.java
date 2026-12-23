package com.instancescale.aiskill.tools;

import com.instancescale.aiskill.annotation.ToolDefinition;
import com.instancescale.aiskill.core.Skill;
import com.instancescale.aiskill.core.SkillCatalog;
import com.instancescale.aiskill.core.SkillSource;
import com.instancescale.aiskill.tool.ToolResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.ObjectProvider;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 系统工具目录查询工具：列出当前系统已加载的所有 Skills 和 Tools。
 *
 * <p>两阶段 Agent 执行模式中的特殊 Skill：当用户询问系统能力时（如"有哪些工具"、
 * "多少个 tools"），ChatRouter 会路由到此 Skill，返回完整的工具目录。</p>
 *
 * <p>实现 ToolCallbackProvider 接口，通过 @ToolDefinition 注解声明元信息。
 * 其内部调用 SkillCatalog.listAll() 获取所有已注册的 Skill 信息。</p>
 *
 * <p>在 SkillCatalog 中注册为 LOCAL 类型的 Skill，skillId 为 "MetaTool"。</p>
 */
@Slf4j
@ToolDefinition(
        id = "MetaTool",
        name = "系统工具目录",
        description = "查询当前系统已加载的所有 Skills 和 Tools。当用户询问有哪些工具、多少个 tools、系统能力列表、列举工具名称时使用",
        source = SkillSource.LOCAL
)
public class MetaToolProvider implements ToolCallbackProvider {

    private final ObjectProvider<SkillCatalog> skillCatalogProvider;

    public MetaToolProvider(ObjectProvider<SkillCatalog> skillCatalogProvider) {
        this.skillCatalogProvider = skillCatalogProvider;
    }

    @Tool(description = "获取当前系统已加载的所有 Skills 和 Tools，返回 skill 数量、tool 数量及完整名称列表")
    public ToolResult listAllTools() {
        log.info("[MetaToolProvider] 查询系统工具目录");
        return ToolResult.ok(buildToolCatalog());
    }

    @Override
    public ToolCallback[] getToolCallbacks() {
        return ToolCallbacks.from(this);
    }

    private Map<String, Object> buildToolCatalog() {
        List<Skill> skills = skillCatalogProvider.getObject().listAll();
        int totalTools = 0;
        List<Map<String, Object>> items = new java.util.ArrayList<>();
        for (Skill skill : skills) {
            totalTools += skill.getToolCount();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("skillId", skill.getSkillId());
            row.put("name", skill.getName());
            row.put("source", skill.getSource().name());
            row.put("description", skill.getDescription());
            row.put("tools", skill.getToolNames());
            items.add(row);
        }
        Map<String, Object> catalog = new LinkedHashMap<>();
        catalog.put("skillCount", skills.size());
        catalog.put("toolCount", totalTools);
        catalog.put("skills", items);
        return catalog;
    }
}