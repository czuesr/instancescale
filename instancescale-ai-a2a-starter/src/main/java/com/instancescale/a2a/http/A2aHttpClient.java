package com.instancescale.a2a.http;

import java.util.Map;

/**
 * A2A HTTP 客户端抽象：对下游 Agent 的 GET/POST 调用。
 * 默认实现 {@link RestTemplateA2aHttpClient} 基于 Spring RestTemplate。
 *
 * <p>A2A 协议的传输层抽象：封装 HTTP 通信细节，供 A2aAgentCardClient 调用。</p>
 *
 * <p>典型使用场景：</p>
 * <ul>
 *   <li>GET 请求：拉取下游 Agent 的 Agent Card（/.well-known/agent.json）；</li>
 *   <li>POST 请求：发送 JSON-RPC 请求到下游 Agent（tasks/send、tasks/get、tasks/cancel）。</li>
 * </ul>
 *
 * <p>扩展点：应用可替换为 WebClient 实现以支持异步非阻塞通信。</p>
 */
public interface A2aHttpClient {
    /**
     * GET 请求。
     *
     * @param url          完整地址
     * @param responseType 响应类型（如 Map.class）
     * @return 反序列化后的响应体，可能为 null
     */
    <T> T get(String url, Class<T> responseType);

    /**
     * POST JSON 请求。
     *
     * @param url          完整地址
     * @param request      请求体（自动序列化为 JSON）
     * @param responseType 响应类型
     * @return 反序列化后的响应体，可能为 null
     */
    <T> T post(String url, Object request, Class<T> responseType);
}