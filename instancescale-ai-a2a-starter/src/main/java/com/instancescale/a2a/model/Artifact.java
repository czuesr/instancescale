package com.instancescale.a2a.model;

import java.util.List;

/**
 * 任务产物（文件类结果），如最终生成的报告 HTML。
 *
 * <p>当 SkillHandler 执行完成后，除了状态消息外，还可以返回结构化的产物数据。
 * 产物通过 Part 数组携带，支持文本和结构化数据两种格式。</p>
 *
 * <p>典型使用场景：</p>
 * <ul>
 *   <li>报告生成 Agent：返回 HTML 格式的分析报告；</li>
 *   <li>文件处理 Agent：返回处理后的文件内容。</li>
 * </ul>
 *
 * @param name        产物名称，如 "report"
 * @param description 产物类型/说明，如 "text/html"
 * @param parts       产物内容单元（Part 数组）
 */
public record Artifact(String name, String description, List<Part> parts) {}