package com.instancescale.a2a.client;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * AI Gateway 应用启动类。
 *
 * <p>AI Gateway 是多 Agent 架构中的编排层入口：
 * 接收用户请求，通过 LLM 路由到合适的下游 A2A Agent 执行。</p>
 *
 * <p>核心依赖：</p>
 * <ul>
 *   <li>instancescale-ai-a2a-starter：提供 A2A 协议模型和客户端抽象；</li>
 *   <li>Spring AI：提供 ChatClient 和 LLM 集成能力。</li>
 * </ul>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class AIGatewayApplication {
    public static void main(String[] args) {
        SpringApplication.run(AIGatewayApplication.class, args);
    }
}
