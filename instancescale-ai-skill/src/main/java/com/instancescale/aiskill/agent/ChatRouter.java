package com.instancescale.aiskill.agent;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.instancescale.aiskill.config.AiSkillProperties;
import com.instancescale.aiskill.core.Skill;
import com.instancescale.aiskill.core.SkillCatalog;
import com.instancescale.aiskill.spi.ChatClientRegistry;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.chat.client.ChatClient;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 阶段1 路由器：只返回 {@link SkillCatalog} 内的 skillId，幻觉 id 进入 rejected。
 */
@Slf4j
public class ChatRouter {

    private static final Pattern JSON_BLOCK_PATTERN = Pattern.compile("```json(.*?)```", Pattern.DOTALL);
    private final ChatClientRegistry chatClientRegistry;
    private final SkillCatalog skillCatalog;
    private final AiSkillProperties properties;

    public ChatRouter(ChatClientRegistry chatClientRegistry, SkillCatalog skillCatalog, AiSkillProperties properties) {
        this.chatClientRegistry = chatClientRegistry;
        this.skillCatalog = skillCatalog;
        this.properties = properties;
    }

    public List<String> route(String userMessage, String modelName) {
        return routeDetailed(userMessage, modelName).acceptedSkillIds();
    }

    public RouteDecision routeDetailed(String userMessage, String modelName) {
        List<Skill> skills = skillCatalog.listAll();
        if (skills.isEmpty()) {
            return RouteDecision.empty();
        }
        ChatClient chatClient = StringUtils.isBlank(modelName)
                ? chatClientRegistry.getRouterDefaultClient()
                : chatClientRegistry.getRouterClient(modelName);
        String response = chatClient.prompt()
                .system(buildRouterSystemPrompt(skills))
                .user(userMessage)
                .call()
                .content();

        List<String> rawIds = parseSkillIds(response);
        Set<String> known = skills.stream().map(Skill::getSkillId).collect(Collectors.toCollection(LinkedHashSet::new));
        List<String> accepted = new ArrayList<>();
        List<String> rejected = new ArrayList<>();
        for (String skillId : rawIds) {
            if (known.contains(skillId)) {
                accepted.add(skillId);
            } else {
                rejected.add(skillId);
            }
        }
        if (!rejected.isEmpty()) {
            log.warn("[ChatRouter] 丢弃目录外 skillIds: {}", rejected);
        }
        log.info("[ChatRouter] 路由完成: accepted={}, rejected={}", accepted, rejected);
        return new RouteDecision(List.copyOf(accepted), List.copyOf(rejected), response);
    }

    private String buildRouterSystemPrompt(List<Skill> skills) {
        // 渐进披露：路由只见 skillId + 一句话，不把全量 tool schema 塞进上下文
        StringBuilder catalog = new StringBuilder();
        catalog.append("可用 Skills（只选 skillId；具体工具名由执行阶段加载，需要细节时用 searchSkills）:\n");
        for (Skill localSkill : skills) {
            String desc = localSkill.getDescription() == null ? "" : localSkill.getDescription().trim();
            if (desc.length() > 80) {
                desc = desc.substring(0, 80) + "…";
            }
            catalog.append("- ")
                    .append(localSkill.getSkillId())
                    .append(": ")
                    .append(localSkill.getName())
                    .append(" — ")
                    .append(desc)
                    .append('\n');
        }
        return properties.getRouterSystemPrompt() + catalog;
    }

    private List<String> parseSkillIds(String response) {
        if (!StringUtils.isNotBlank(response)) {
            return List.of();
        }
        String jsonText = extractJson(response);
        try {
            JSONObject json = JSON.parseObject(jsonText);
            JSONArray array = json.getJSONArray("skillIds");
            if (array == null || array.isEmpty()) {
                return List.of();
            }
            List<String> skillIds = new ArrayList<>();
            for (int i = 0; i < array.size(); i++) {
                String skillId = array.getString(i);
                if (StringUtils.isNotBlank(skillId)) {
                    skillIds.add(skillId);
                }
            }
            return skillIds;
        } catch (Exception ex) {
            log.warn("[SkillRouter] 解析路由结果失败: {}", response, ex);
            return List.of();
        }
    }

    private String extractJson(String response) {
        String trimmed = response.trim();
        if (trimmed.startsWith("```json")) {
            trimmed = trimmed.replaceAll("^```json\\s*", "").replaceAll("```$", "").trim();
        }
        Matcher matcher = JSON_BLOCK_PATTERN.matcher(trimmed);
        if (matcher.find()) {
            return matcher.group(1).trim();
        }
        return trimmed;
    }
}
