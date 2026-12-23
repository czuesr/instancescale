package com.instancescale.aiskill.tool;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 结构化工具结果（对齐 Claude/Codex tool 输出契约：ok / data / error）。
 * Spring AI 会把返回对象序列化为 JSON 再喂给模型。
 */
public record ToolResult(boolean ok, Object data, String error) {

    public static ToolResult ok(Object data) {
        return new ToolResult(true, data, null);
    }

    public static ToolResult fail(String error) {
        return new ToolResult(false, null, error == null ? "unknown error" : error);
    }

    public Map<String, Object> asMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ok", ok);
        if (data != null) {
            m.put("data", data);
        }
        if (error != null) {
            m.put("error", error);
        }
        return m;
    }
}
