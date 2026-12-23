package com.instancescale.a2a.model;

import java.util.Map;

/**
 * 消息内容单元（A2A Part）。
 * 支持两种形态：
 * <ul>
 *   <li>文本：{@link #text(String)}，type=text —— 用于传递自然语言文本内容；</li>
 *   <li>结构化数据：{@link #data(Map)}，type=data —— 用于传递 JSON 结构化数据。</li>
 * </ul>
 *
 * <p>A2A 协议的消息内容采用 Part 数组结构，类似多模态消息模型。
 * 每个 Part 带有 type 标识，接收方可按类型解析处理。</p>
 *
 * @param type 类型：text / data
 * @param text 文本内容（type=text 时使用）
 * @param data 结构化数据（type=data 时使用）
 */
public record Part(String type, String text, Map<String, Object> data) {
    public static Part text(String text) {
        return new Part("text", text, null);
    }

    public static Part data(Map<String, Object> data) {
        return new Part("data", null, data);
    }
}