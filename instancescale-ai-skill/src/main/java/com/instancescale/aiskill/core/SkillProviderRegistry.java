package com.instancescale.aiskill.core;

import com.instancescale.mcp.client.core.Mcp;
import com.instancescale.mcp.client.core.McpToolRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Skill 工具提供者注册表：管理所有 Skill 对应的 ToolCallbackProvider。
 *
 * <p>两阶段 Agent 执行模式中的工具加载器：在阶段2中，按路由命中的 skillId 列表
 * 加载对应的 ToolCallback 数组，注入到 ChatClient 的 ToolCallAdvisor 中。</p>
 *
 * <p>注册流程：</p>
 * <ul>
 *   <li>阶段1（registerLocalProviders）：扫描 Spring 容器中所有 ToolCallbackProvider Bean，
 *       按 skillId 建立索引；</li>
 *   <li>阶段2（registerMcpProviders）：从 McpToolRegistry 获取 MCP 工具的 ToolCallbackProvider，
 *       按 mcpId 建立索引。</li>
 * </ul>
 *
 * <p>使用方式：TwoStageAgentExecutor 调用 getToolCallbacksBySkillIds(skillIds)，
 * 获取路由命中的工具数组，注入到 ChatClient 请求中。</p>
 */
@Slf4j
public class SkillProviderRegistry implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ObjectProvider<McpToolRegistry> mcpToolRegistryProvider;
    private final Map<String, ToolCallbackProvider> providerIndex = new ConcurrentHashMap<>();

    public SkillProviderRegistry(ApplicationContext applicationContext,
                                 ObjectProvider<McpToolRegistry> mcpToolRegistryProvider) {
        this.applicationContext = applicationContext;
        this.mcpToolRegistryProvider = mcpToolRegistryProvider;
    }

    @Override
    public void afterSingletonsInstantiated() {
        registerLocalProviders();
        registerMcpProviders();
        log.info("[SkillProviderRegistry] 工具注册完成: providerIndex.size={}", providerIndex.size());
    }

    private void registerLocalProviders() {
        Map<String, ToolCallbackProvider> providers = applicationContext.getBeansOfType(ToolCallbackProvider.class);
        log.info("[SkillProviderRegistry] 找到本地 ToolCallbackProvider 数量:{}", providers.size());
        providers.forEach((beanName, provider) -> {
            String skillId = SkillIdResolver.resolveSkillId(provider);
            providerIndex.put(skillId, provider);
            log.info("[SkillProviderRegistry] 注册本地工具: class={}, skillId={}", provider.getClass().getName(), skillId);
        });
    }

    private void registerMcpProviders() {
        McpToolRegistry mcpToolRegistry = mcpToolRegistryProvider.getIfAvailable();
        if (mcpToolRegistry == null) {
            log.info("[SkillProviderRegistry] MCP 未启用，跳过 MCP 工具注册");
            return;
        }
        List<Mcp> mcps = mcpToolRegistry.listAll();
        mcps.forEach(mcp -> mcpToolRegistry.getProvider(mcp.getMcpId()).ifPresent(provider -> {
            providerIndex.put(mcp.getMcpId(), provider);
            log.info("[SkillProviderRegistry] 注册 MCP 工具: skillId={}, tools={}", mcp.getMcpId(), mcp.getToolCount());
        }));
    }

    /**
     * 阶段2： 按路由命中 skillId 列表，只加载 命中的 skillId 的工具
     *
     * @param skillIds
     * @return
     */
    public ToolCallback[] getToolCallbacksBySkillIds(List<String> skillIds) {
        if (skillIds == null || skillIds.isEmpty()) {
            return new ToolCallback[0];
        }
        List<ToolCallback> tools = skillIds.stream()
                .map(providerIndex::get)
                .filter(Objects::nonNull)
                .flatMap(provider -> Arrays.stream(provider.getToolCallbacks()))
                .toList();
        log.debug("[SkillProviderRegistry] 按 skill 获取工具: skillIds={}, count={}", skillIds, tools.size());
        return tools.toArray(new ToolCallback[0]);
    }

    public Map<String, ToolCallbackProvider> getProviderIndex() {
        return Collections.unmodifiableMap(providerIndex);
    }
}