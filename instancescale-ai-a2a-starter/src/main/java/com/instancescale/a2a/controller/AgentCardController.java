package com.instancescale.a2a.controller;

import com.instancescale.a2a.config.A2aProperties;
import com.instancescale.a2a.model.AgentCard;
import com.instancescale.a2a.model.Skill;
import com.instancescale.a2a.skill.SkillHandler;
import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Agent Card 端点：GET /.well-known/agent.json。
 * 向下游（编排 Agent）暴露本 Agent 的名称、能力描述与 Skill 清单，
 * 编排侧订阅此卡片后即可路由任务。
 *
 * <p>A2A 协议的发现机制：遵循 Agent Card 规范，通过标准端点暴露能力信息。
 * 编排 Agent 启动时自动拉取所有下游 Agent 的 Agent Card，构建路由表。</p>
 *
 * <p>数据来源：A2aProperties 提供 Agent 基本信息，SkillHandler 列表提供能力清单。
 * AgentCardController 自动扫描所有 SkillHandler Bean 并映射为 Skill 对象。</p>
 */
@RestController
@AllArgsConstructor
public class AgentCardController {

    private final A2aProperties properties;
    private final List<SkillHandler> skillHandlers;

    @GetMapping("/.well-known/agent.json")
    public AgentCard agentCard() {
        AgentCard card = new AgentCard();
        card.setName(properties.getName());
        card.setDescription(properties.getDescription());
        card.setUrl(properties.getUrl());
        card.setVersion(properties.getVersion());
        card.setStreaming(properties.isStreaming());
        card.setPushNotifications(properties.isPushNotifications());
        card.setDefaultInputModes(properties.getDefaultInputModes());
        card.setDefaultOutputModes(properties.getDefaultOutputModes());
        card.setSkills(buildSkills());
        return card;
    }

    private List<Skill> buildSkills() {
        return skillHandlers.stream().map(handler -> {
            Skill skill = new Skill();
            skill.setId(handler.skillId());
            skill.setName(handler.skillName());
            skill.setDescription(handler.skillDescription());
            skill.setTags(handler.skillTags());
            skill.setExamples(handler.skillExamples());
            skill.setInputModes(handler.skillInputModes());
            skill.setOutputModes(handler.skillOutputModes());
            return skill;
        }).toList();
    }
}
