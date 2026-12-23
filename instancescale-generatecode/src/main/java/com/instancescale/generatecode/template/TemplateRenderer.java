package com.instancescale.generatecode.template;

import java.util.Map;

/**
 * 模板渲染器接口。
 * <p>
 * 定义代码生成过程中模板内容的渲染能力。
 * 实现类负责将模板字符串与上下文数据结合，输出最终的代码文本。
 * </p>
 *
 * @author InstanceScale
 */
public interface TemplateRenderer {

    /**
     * 渲染模板内容。
     *
     * @param templateContent 模板字符串，包含变量占位符（如 ${varName}）和控制指令（如 #if、#foreach）
     * @param context         上下文数据，键值对形式，用于替换模板中的变量占位符
     * @return 渲染后的最终字符串
     */
    String render(String templateContent, Map<String, Object> context);
}
