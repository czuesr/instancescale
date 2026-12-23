package com.instancescale.a2a.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * A2A 协议配置属性，前缀 instancescale.ai.a2a。
 *
 * <p>控制 A2A Agent Server 端点的行为，包括 Agent 元信息、通信模式、超时配置等。</p>
 *
 * <p>关键配置项说明：</p>
 * <ul>
 *   <li>enabled：是否启用 A2A Agent Server 端点，默认 true；</li>
 *   <li>name/description/url：Agent Card 元信息，编排 Agent 通过这些信息识别和路由；</li>
 *   <li>taskTimeout：SkillHandler 执行超时时间，默认 120 秒，超时后任务标记为 FAILED。</li>
 * </ul>
 */
@Data
@ConfigurationProperties(prefix = "instancescale.ai.a2a")
public class A2aProperties {

    /**
     * 是否启用 A2A Agent Server 端点。
     */
    private boolean enabled = true;

    /**
     * Agent 名称，出现在 Agent Card 中，编排 Agent 通过此名称路由任务。
     */
    private String name;

    /**
     * Agent 描述，出现在 Agent Card 中，供编排 Agent 了解能力。
     */
    private String description = "";

    /**
     * Agent 对外访问 URL (Orchestrator tasks/send 调用的 Base URL)。
     */
    private String url = "http://localhost:8080";

    /**
     * Agent 版本号。
     */
    private String version = "1.0.0";

    /**
     * 是否支持流式响应。
     */
    private boolean streaming = false;

    /**
     * 是否支持推送通知。
     */
    private boolean pushNotifications = false;

    /**
     * 默认输入模式。
     */
    private List<String> defaultInputModes = List.of("text");

    /**
     * 默认输出模式。
     */
    private List<String> defaultOutputModes = List.of("text", "data");

    /**
     * Skill 同步执行超时（用于阻塞式 SkillHandler）。
     * 超时后任务标记为 FAILED，附带 timeout 元数据。
     */
    private Duration taskTimeout = Duration.ofSeconds(120);

    /**
     * 任务仓库 TTL（内存清理 / Redis key 过期），默认 10 分钟。
     */
    private Duration taskTtl = Duration.ofMinutes(10);

    /**
     * 任务仓库：memory（默认）| redis（需 StringRedisTemplate）。
     */
    private String taskStore = "memory";
}