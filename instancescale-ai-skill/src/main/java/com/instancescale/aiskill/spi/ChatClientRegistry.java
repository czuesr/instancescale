package com.instancescale.aiskill.spi;

import org.springframework.ai.chat.client.ChatClient;

/**
 * 上层应用提供的 ChatClient 访问入口（SPI 接口）。
 *
 * <p>两阶段 Agent 执行模式中的 LLM 客户端抽象：将模型配置、Memory Advisor 等应用细节
 * 隔离在业务层，Skill 框架仅通过此接口获取 ChatClient。</p>
 *
 * <p>阶段分离设计：</p>
 * <ul>
 *   <li>路由阶段（Router）：建议无 Memory，避免路由决策被历史对话污染；</li>
 *   <li>执行阶段（Executor）：可按需挂载 Memory，支持多轮对话上下文。</li>
 * </ul>
 *
 * <p>实现方需在 LLM 项目中实现此接口，提供带模型配置、Memory Advisor 的 ChatClient。</p>
 */
public interface ChatClientRegistry {

    /**
     * 路由阶段使用，建议无 Memory，避免污染用户会话。
     */
    ChatClient getRouterClient(String modelName);

    ChatClient getRouterDefaultClient();

    /**
     * 执行阶段使用，可按需挂载 Memory。
     */
    ChatClient getExecutorClient(String modelName);

    ChatClient getExecutorDefaultClient();
}