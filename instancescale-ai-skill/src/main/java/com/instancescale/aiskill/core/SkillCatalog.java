package com.instancescale.aiskill.core;

import com.instancescale.mcp.client.core.Mcp;
import com.instancescale.mcp.client.spi.McpContributor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationContext;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Skill 目录：管理所有 Skill 的注册与查询。
 *
 * <p>两阶段 Agent 执行模式中的路由目录：存储所有可用 Skill 的元信息，
 * 供 ChatRouter 在阶段1中查询可用能力，供 SkillProviderRegistry 在阶段2中加载工具。</p>
 *
 * <p>注册来源：</p>
 * <ul>
 *   <li>本地 Skill：扫描 Spring 容器中所有 ToolCallbackProvider Bean，
 *       通过 SkillIdResolver 解析元信息后注册；</li>
 *   <li>MCP Skill：通过 McpContributor.listAllSkills() 获取远程 MCP 服务的能力描述后注册。</li>
 * </ul>
 *
 * <p>初始化时机：监听 ContextRefreshedEvent，在 Spring 容器刷新完成后自动注册。</p>
 *
 * <p>数据流向：</p>
 * <pre>
 * SkillCatalog → ChatRouter（阶段1：路由决策）
 * SkillCatalog → MetaToolProvider（系统工具目录查询）
 * SkillProviderRegistry → TwoStageAgentExecutor（阶段2：加载工具）
 * </pre>
 */
@Slf4j
public class SkillCatalog {

    private final ApplicationContext applicationContext;
    private final ObjectProvider<McpContributor> mcpContributorObjectProvider;
    private final Map<String, Skill> catalog;
    private volatile boolean initialized;

    public SkillCatalog(ApplicationContext applicationContext,
                        ObjectProvider<McpContributor> mcpContributorObjectProvider) {
        this.applicationContext = applicationContext;
        this.mcpContributorObjectProvider = mcpContributorObjectProvider;
        this.catalog = new ConcurrentHashMap<>();
    }

    @EventListener(ContextRefreshedEvent.class)
    public void init(ContextRefreshedEvent event) {
        if (getMcpApplicationContext().getParent() != null || initialized) {
            return;
        }
        initialized = true;
        registerLocalSkills();
        registerMcpSkills();
        log.info("[SkillCatalog] 目录初始化完成: size={}", catalog.size());
    }

    public List<Skill> listAll() {
        return List.copyOf(catalog.values());
    }

    public Optional<Skill> getSkillById(String skillId) {
        return Optional.ofNullable(catalog.get(skillId));
    }

    private ApplicationContext getMcpApplicationContext() {
        return this.applicationContext;
    }

    private void registerLocalSkills() {
        applicationContext.getBeansOfType(ToolCallbackProvider.class).forEach((beanName, provider) -> {
            String skillId = SkillIdResolver.resolveSkillId(provider);
            Skill skill = buildLocalSkill(skillId, provider);
            catalog.put(skillId, skill);
            log.info("[SkillCatalog] 注册本地 Skill：{} ({} tools)", skillId, skill.getToolCount());
        });
    }

    private void registerMcpSkills() {
        McpContributor mcpContributor = mcpContributorObjectProvider.getIfAvailable();
        if (mcpContributor == null) {
            log.info("[SkillCatalog] MCP 未启用，跳过 MCP Skill 目录");
            return;
        }
        // MCP 元素直接来自 McpContributor，不再反查 Provider
        for (Mcp mcp : mcpContributor.listAllSkills()) {
            Skill skill = Skill.builder()
                    .skillId(mcp.getMcpId())
                    .name(mcp.getName())
                    .description(mcp.getDescription())
                    .providerClass("com.instancescale.mcp.client.core.McpProvider")
                    .toolCount(mcp.getToolCount())
                    .toolNames(mcp.getToolNames())
                    .source(SkillSource.MCP)
                    .build();
            catalog.put(mcp.getMcpId(), skill);
            log.info("[SkillCatalog] 注册 MCP Skill: {} ({} tools)", mcp.getMcpId(), skill.getToolCount());
        }
    }

    private Skill buildLocalSkill(String skillId, ToolCallbackProvider provider) {
        List<String> toolNames = new ArrayList<>();
        for (ToolCallback callback : provider.getToolCallbacks()) {
            toolNames.add(callback.getToolDefinition().name());
        }
        return Skill.builder()
                .skillId(skillId)
                .name(SkillIdResolver.resolveSkillName(provider))
                .description(SkillIdResolver.resolveSkillDescription(provider))
                .providerClass(provider.getClass().getName())
                .toolNames(toolNames)
                .toolCount(toolNames.size())
                .source(SkillIdResolver.resolveSkillSource(provider))
                .build();
    }
}