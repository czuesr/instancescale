package com.instancescale.a2a.model;

import lombok.Data;

import java.util.List;

/**
 * Skill 能力描述（Agent Card 中 skills 数组的元素），
 * 与 {@link com.instancescale.a2a.skill.SkillHandler} 的元信息一一对应。
 *
 * <p>Agent Card 的核心组成部分：编排 Agent 通过解析 Skill 列表了解下游 Agent 的能力，
 * 据此进行路由决策。每个 Skill 包含 id、name、description 等元信息。</p>
 *
 * <p>与 SkillHandler 的映射关系：</p>
 * <ul>
 *   <li>id → SkillHandler.skillId()：路由标识；</li>
 *   <li>name → SkillHandler.skillName()：展示名称；</li>
 *   <li>description → SkillHandler.skillDescription()：能力描述；</li>
 *   <li>inputModes/outputModes：输入输出格式声明。</li>
 * </ul>
 */
@Data
public class Skill {
    private String id;
    private String name;
    private String description;
    private List<String> tags;
    private List<String> examples;
    private List<String> inputModes;
    private List<String> outputModes;
}