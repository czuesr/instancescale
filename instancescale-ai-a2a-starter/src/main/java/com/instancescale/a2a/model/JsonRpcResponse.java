package com.instancescale.a2a.model;

import lombok.Data;

/**
 * JSON-RPC 2.0 响应结构。
 * 成功时携带 result，失败时携带 error（二者互斥）。
 *
 * <p>A2A 协议的响应格式，遵循 JSON-RPC 2.0 规范。</p>
 *
 * <p>成功响应示例：</p>
 * <pre>
 * { "jsonrpc": "2.0", "result": { "id": "task-001", "state": "COMPLETED", ... }, "id": "req-abc123" }
 * </pre>
 *
 * <p>错误响应示例：</p>
 * <pre>
 * { "jsonrpc": "2.0", "error": { "code": -32602, "message": "unknown skill" }, "id": "req-abc123" }
 * </pre>
 */
@Data
public class JsonRpcResponse {
    private String jsonrpc = "2.0";
    private Object result;
    private JsonRpcError error;
    private String id;

    public static JsonRpcResponse success(Object result, String id) {
        JsonRpcResponse resp = new JsonRpcResponse();
        resp.result = result;
        resp.id = id;
        return resp;
    }

    public static JsonRpcResponse error(int code, String message, String id) {
        JsonRpcResponse resp = new JsonRpcResponse();
        resp.error = new JsonRpcError(code, message);
        resp.id = id;
        return resp;
    }

    @Data
    public static class JsonRpcError {
        private final int code;
        private final String message;
    }
}