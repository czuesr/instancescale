package com.instancescale.aiskill.config;

import com.instancescale.aiskill.agent.ChatRouter;
import com.instancescale.aiskill.agent.TwoStageAgentExecutor;
import com.instancescale.aiskill.core.SkillCatalog;
import com.instancescale.aiskill.core.SkillProviderRegistry;
import com.instancescale.aiskill.spi.ChatClientRegistry;
import com.instancescale.aiskill.tools.AgentControlToolProvider;
import com.instancescale.aiskill.tools.MetaToolProvider;
import com.instancescale.mcp.client.core.McpToolRegistry;
import com.instancescale.mcp.client.spi.McpContributor;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

/**
 * AI Skill 框架自动配置类。
 *
 * <p>装配两阶段 Agent 执行模式的所有核心组件：</p>
 * <ul>
 *   <li>SkillProviderRegistry：管理所有 Skill 的 ToolCallbackProvider 注册表；</li>
 *   <li>SkillCatalog：Skill 目录，存储所有 Skill 的元信息；</li>
 *   <li>MetaToolProvider：系统工具目录查询工具；</li>
 *   <li>ChatRouter：阶段1 路由器，根据用户意图选择 skillId；</li>
 *   <li>TwoStageAgentExecutor：阶段2 执行器，加载工具并组装 ChatClient 请求。</li>
 * </ul>
 *
 * <p>装配条件：</p>
 * <ul>
 *   <li>ChatRouter 和 TwoStageAgentExecutor 需要 ChatClientRegistry 才会装配（@ConditionalOnBean）；</li>
 *   <li>所有 Bean 均标注 @ConditionalOnMissingBean，应用可自行覆盖。</li>
 * </ul>
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "instancescale.ai.skill", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(AiSkillProperties.class)
public class AiSkillAutoConfiguration {

    /**
     * Skill 工具提供者注册表：按 skillId 索引所有 ToolCallbackProvider。
     * 在 SmartInitializingSingleton 阶段自动扫描容器并注册本地/MCP 工具。
     */
    @Bean
    @ConditionalOnMissingBean
    public SkillProviderRegistry skillProviderRegistry(ApplicationContext applicationContext,
                                                       ObjectProvider<McpToolRegistry> mcpToolRegistryProvider) {
        return new SkillProviderRegistry(applicationContext, mcpToolRegistryProvider);
    }

    /**
     * Skill 目录：存储所有 Skill 的元信息，供 ChatRouter 路由决策使用。
     * 监听 ContextRefreshedEvent 自动初始化。
     */
    @Bean
    @ConditionalOnMissingBean
    public SkillCatalog skillCatalog(ApplicationContext applicationContext, ObjectProvider<McpContributor> mcpContributorProvider) {
        return new SkillCatalog(applicationContext, mcpContributorProvider);
    }

    /**
     * 系统工具目录查询工具：用户询问系统能力时返回所有 Skill 和 Tool 列表。
     */
    @Bean
    @ConditionalOnMissingBean
    public MetaToolProvider metaToolProvider(ObjectProvider<SkillCatalog> skillCatalogObjectProvider) {
        return new MetaToolProvider(skillCatalogObjectProvider);
    }

    @Bean
    @ConditionalOnMissingBean
    public AgentControlToolProvider agentControlToolProvider(ObjectProvider<SkillCatalog> skillCatalogObjectProvider) {
        return new AgentControlToolProvider(skillCatalogObjectProvider);
    }

    /**
     * 阶段1 路由器：根据用户问题从 SkillCatalog 中选择合适的 skillId。
     * 仅在 ChatClientRegistry 可用时装配（需要 LLM 客户端进行路由决策）。
     */
    @Bean
    @ConditionalOnBean(ChatClientRegistry.class)
    @ConditionalOnMissingBean
    public ChatRouter skillRouter(ChatClientRegistry chatClientRegistry,
                                  SkillCatalog skillCatalog,
                                  AiSkillProperties properties) {
        return new ChatRouter(chatClientRegistry, skillCatalog, properties);
    }

    /**
     * 阶段2 执行器：按路由命中的 skillId 加载 ToolCallback，组装 ChatClient 请求。
     * 仅在 ChatClientRegistry 可用时装配。
     */
    @Bean
    @ConditionalOnBean(ChatClientRegistry.class)
    @ConditionalOnMissingBean
    public TwoStageAgentExecutor twoStageAgentExecutor(ChatRouter chatRouter,
                                                       SkillProviderRegistry skillProviderRegistry,
                                                       ChatClientRegistry chatClientRegistry,
                                                       ToolCallingManager toolCallingManager,
                                                       AiSkillProperties properties,
                                                       AgentControlToolProvider agentControlToolProvider) {
        return new TwoStageAgentExecutor(chatRouter, skillProviderRegistry, chatClientRegistry,
                toolCallingManager, properties, agentControlToolProvider);
    }
}
