package com.instancescale.a2a.model;

import java.util.Map;

/**
 * JSON-RPC 2.0 请求结构。
 *
 * <p>A2A 协议采用 JSON-RPC 2.0 作为通信协议，所有 Agent 间交互均通过此结构完成。</p>
 *
 * <p>典型调用示例：</p>
 * <pre>
 * {
 *   "jsonrpc": "2.0",
 *   "method": "tasks/send",
 *   "params": { "id": "task-001", "skillId": "weather", "history": [...] },
 *   "id": "req-abc123"
 * }
 * </pre>
 *
 * <p>支持的 method：tasks/send、tasks/get、tasks/cancel。</p>
 *
 * @param jsonrpc 协议版本，固定 "2.0"
 * @param method  方法名，如 tasks/send
 * @param params  方法入参（Map 结构，按 method 不同包含不同字段）
 * @param id      请求 ID，用于关联响应（调用方可据此匹配请求与响应）
 */
public record JsonRpcRequest(String jsonrpc, String method, Map<String, Object> params, String id) {}