package com.instancescale.a2a.client.controller;

import com.instancescale.a2a.client.client.OrchestratorAgent;
import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * AI Gateway REST 端点：用户请求的统一入口。
 *
 * <p>提供 /api/gateway/ask 接口，接收用户请求并委托给 OrchestratorAgent 处理。
 * OrchestratorAgent 会通过 LLM 路由到合适的下游 Agent，返回执行结果。</p>
 *
 * <p>请求流程：用户请求 → GatewayController → OrchestratorAgent → LLM 路由 → 下游 Agent → 结果返回</p>
 */
@RestController
@AllArgsConstructor
@RequestMapping("/api/gateway")
public class GatewayController {

    private final OrchestratorAgent orchestratorAgent;

    @GetMapping("/ask")
    public String ask(@RequestParam("request") String request) {
        return orchestratorAgent.handle(request);
    }
}
