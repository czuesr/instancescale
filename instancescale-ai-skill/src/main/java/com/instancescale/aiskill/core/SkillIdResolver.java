package com.instancescale.aiskill.core;

import com.instancescale.aiskill.annotation.ToolDefinition;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.util.StringUtils;

/**
 * SkillIdResolver：从 ToolCallbackProvider 解析 Skill 元信息。
 *
 * <p>两阶段 Agent 执行模式中的元信息解析器：负责从 ToolCallbackProvider 类中
 * 提取 skillId、name、description、source 等元信息。</p>
 *
 * <p>解析策略：</p>
 * <ul>
 *   <li>优先使用 @ToolDefinition 注解中的显式声明；</li>
 *   <li>若未声明，则从类名自动推导（如 ProductToolProvider → product）。</li>
 * </ul>
 *
 * <p>命名规范：ToolCallbackProvider 实现类的命名建议为 XxxToolProvider，
 * SkillIdResolver 会自动去掉 ToolProvider/Tool 后缀，取首字母小写作为 skillId。</p>
 */

public final class SkillIdResolver {

    private static final String PREFIX = "skill_";
    private SkillIdResolver() {
    }

    public static String resolveSkillId(ToolCallbackProvider provider) {
        ToolDefinition definition = provider.getClass().getAnnotation(ToolDefinition.class);
        if (definition != null && StringUtils.hasText(definition.id())) {
            return definition.id();
        }
        return resolveFromClassName(provider.getClass().getSimpleName());
    }

    public static String resolveSkillName(ToolCallbackProvider provider) {
        ToolDefinition definition = provider.getClass().getAnnotation(ToolDefinition.class);
        if (definition != null && StringUtils.hasText(definition.name())) {
            return definition.name();
        }
        return resolveFromClassName(provider.getClass().getSimpleName());
    }

    public static String resolveSkillDescription(ToolCallbackProvider provider) {
        ToolDefinition definition = provider.getClass().getAnnotation(ToolDefinition.class);
        if (definition != null && StringUtils.hasText(definition.description())) {
            return definition.description();
        }
        return "提供 " + resolveSkillName(provider) + " 相关能力";
    }

    public static SkillSource resolveSkillSource(ToolCallbackProvider provider) {
        ToolDefinition definition = provider.getClass().getAnnotation(ToolDefinition.class);
        return definition != null ? definition.source() : SkillSource.LOCAL;
    }
    /**
     * 本项目中的 name 命名格式是 ProductToolProvider
     *
     * @param simpleName
     * @return 1. 如果符合ProductToolProvider 规范，返回值 是product
     * 2. 如果不符合规范，就返回InstanceScale_ + 原始数据
     */
    private static String resolveFromClassName(String simpleName) {
        String base = simpleName.replace("ToolProvider", "")
                .replace("Tool", "");
        if (!StringUtils.hasText(base)) {
            return PREFIX + simpleName;
        }
        return base.substring(0, 1).toLowerCase() + base.substring(1);
    }
}