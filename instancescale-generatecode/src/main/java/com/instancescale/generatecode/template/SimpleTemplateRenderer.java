package com.instancescale.generatecode.template;

import java.lang.reflect.Method;
import java.util.*;

/**
 * 简易模板渲染器实现。
 * <p>
 * 支持以下模板语法：
 * <ul>
 *   <li>{@code ${variable}} — 变量占位符，支持点号表达式（如 {@code ${col.javaType}}）</li>
 *   <li>{@code #if(condition)}...#{else}...#{end} — 条件判断，支持 ==、!= 和布尔值</li>
 *   <li>{@code #foreach($var in ${list})}...#{end} — 循环遍历集合</li>
 * </ul>
 * </p>
 * <p>
 * 变量解析支持 Map 和 POJO（通过反射调用 getter 方法）。
 * </p>
 *
 * @author InstanceScale
 */
public class SimpleTemplateRenderer implements TemplateRenderer {

    /**
     * 渲染模板内容。
     *
     * @param template 模板字符串
     * @param context  上下文变量映射
     * @return 渲染后的字符串，控制指令标记已被清除
     */
    @Override
    public String render(String template, Map<String, Object> context) {
        if (template == null || context == null) return template;

        String result = template;
        result = result.replace("#{if(", "#if(")
                       .replace("#{else}", "${__else__}")
                       .replace("#{end}", "${__end__}")
                       .replace("#end", "${__end__}");

        result = processForeach(result, new HashMap<>(context));
        result = processIf(result, new HashMap<>(context));
        result = processPlaceholders(result, context);
        result = result.replace("${__else__}", "").replace("${__end__}", "");
        result = result.replaceAll("(?m)^[ \t]*\n", "");

        return result;
    }

    /**
     * 处理 #foreach 循环指令。
     * <p>
     * 语法：{@code #foreach($var in ${collection})} ... #{end}
     * 对集合中的每个元素展开循环体，并将当前元素绑定到循环变量。
     * 支持嵌套循环。
     * </p>
     *
     * @param template 包含 #foreach 指令的模板
     * @param context  上下文变量映射
     * @return 展开后的模板字符串
     */
    private String processForeach(String template, Map<String, Object> context) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < template.length()) {
            int feStart = template.indexOf("#foreach(", i);
            if (feStart < 0) {
                sb.append(template.substring(i));
                break;
            }
            sb.append(template, i, feStart);

            int parenEnd = template.indexOf(")", feStart);
            if (parenEnd < 0) {
                sb.append(template.substring(feStart));
                break;
            }

            String header = template.substring(feStart + 9, parenEnd).trim();
            int inPos = header.indexOf(" in ");
            if (inPos < 0) {
                sb.append(template.substring(feStart, parenEnd + 1));
                i = parenEnd + 1;
                continue;
            }

            String varName = header.substring(0, inPos).trim();
            if (varName.startsWith("$")) varName = varName.substring(1);

            String listRef = header.substring(inPos + 4).trim();
            if (listRef.startsWith("${") && listRef.endsWith("}")) {
                listRef = listRef.substring(2, listRef.length() - 1);
            }

            int endPos = findMatchingEnd(template, parenEnd + 1);
            if (endPos < 0) {
                sb.append(template.substring(feStart));
                break;
            }

            String body = template.substring(parenEnd + 1, endPos);

            Object listObj = resolveValue(listRef, context);
            if (listObj instanceof Collection<?>) {
                for (Object item : (Collection<?>) listObj) {
                    Map<String, Object> iterCtx = new HashMap<>(context);
                    iterCtx.put(varName, item);
                    String expanded = processForeach(body, iterCtx);
                    expanded = processPlaceholders(expanded, iterCtx);
                    sb.append(expanded);
                }
            }

            i = endPos + 11;
        }
        return sb.toString();
    }

    /**
     * 处理 #if 条件判断指令。
     * <p>
     * 语法：{@code #if(condition)} ... #{else} ... #{end}
     * 支持嵌套的 #if 和 #foreach 指令，通过深度计数器正确匹配内层的 end 标记。
     * </p>
     *
     * @param template 包含 #if 指令的模板
     * @param context  上下文变量映射
     * @return 条件处理后的模板字符串
     */
    private String processIf(String template, Map<String, Object> context) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < template.length()) {
            int ifStart = template.indexOf("#if(", i);
            if (ifStart < 0) {
                sb.append(template.substring(i));
                break;
            }
            sb.append(template, i, ifStart);

            int parenEnd = template.indexOf(")", ifStart);
            if (parenEnd < 0) {
                sb.append(template.substring(ifStart));
                break;
            }

            String conditionExpr = template.substring(ifStart + 4, parenEnd).trim();

            int endPos = findMatchingEnd(template, parenEnd + 1);
            if (endPos < 0) {
                sb.append(template.substring(ifStart));
                break;
            }

            int elsePos = -1;
            int depth = 0;
            int searchPos = parenEnd + 1;
            while (searchPos < endPos) {
                int nextFE = template.indexOf("#foreach(", searchPos);
                int nextFI = template.indexOf("#if(", searchPos);
                int nextEL = template.indexOf("${__else__}", searchPos);
                int nextEnd = template.indexOf("${__end__}", searchPos);

                int earliest = Integer.MAX_VALUE;
                String type = null;
                if (nextEnd >= 0 && nextEnd < endPos && nextEnd < earliest) { earliest = nextEnd; type = "end"; }
                if (nextFE >= 0 && nextFE < endPos && nextFE < earliest) { earliest = nextFE; type = "fe"; }
                if (nextFI >= 0 && nextFI < endPos && nextFI < earliest) { earliest = nextFI; type = "fi"; }
                if (nextEL >= 0 && nextEL < endPos && nextEL < earliest) { earliest = nextEL; type = "el"; }

                if (type == null) break;

                if ("el".equals(type)) {
                    if (depth == 0) {
                        elsePos = earliest;
                        break;
                    }
                    searchPos = earliest + 10;
                } else if ("end".equals(type)) {
                    if (depth == 0) break;
                    depth--;
                    searchPos = earliest + 11;
                } else {
                    depth++;
                    searchPos = earliest + ("fe".equals(type) ? 9 : 4);
                }
            }

            String trueBody, falseBody;
            if (elsePos > 0) {
                trueBody = template.substring(parenEnd + 1, elsePos);
                falseBody = template.substring(elsePos + 10, endPos);
            } else {
                trueBody = template.substring(parenEnd + 1, endPos);
                falseBody = "";
            }

            String resolvedCondition = processPlaceholders(conditionExpr, context);
            boolean truthy = evaluateCondition(resolvedCondition);

            if (truthy) {
                sb.append(processIf(trueBody, context));
            } else {
                sb.append(processIf(falseBody, context));
            }

            i = endPos + 11;
        }
        return sb.toString();
    }

    /**
     * 查找与当前位置匹配的 ${__end__} 标记。
     * <p>
     * 通过深度计数器处理嵌套的 #foreach/#if 结构，
     * 确保正确匹配最外层的 end 标记。
     * </p>
     *
     * @param template 模板字符串
     * @param fromPos  开始搜索的位置
     * @return 匹配的 ${__end__} 标记的位置，未找到返回 -1
     */
    private int findMatchingEnd(String template, int fromPos) {
        int depth = 1;
        int pos = fromPos;
        while (depth > 0 && pos < template.length()) {
            int fe = template.indexOf("#foreach(", pos);
            int fi = template.indexOf("#if(", pos);
            int end = template.indexOf("${__end__}", pos);

            int earliest = Integer.MAX_VALUE;
            String type = null;
            if (end >= 0 && end < earliest) { earliest = end; type = "end"; }
            if (fe >= 0 && fe < earliest) { earliest = fe; type = "fe"; }
            if (fi >= 0 && fi < earliest) { earliest = fi; type = "if"; }

            if (type == null) return -1;

            if ("end".equals(type)) {
                depth--;
                if (depth == 0) return earliest;
                pos = earliest + 11;
            } else if ("fe".equals(type)) {
                depth++;
                pos = earliest + 9;
            } else {
                depth++;
                pos = earliest + 4;
            }
        }
        return -1;
    }

    /**
     * 计算条件表达式的布尔值。
     * <p>
     * 支持以下表达式格式：
     * <ul>
     *   <li>字面量 "true" / "false"</li>
     *   <li>相等判断：{@code var == "value"}、{@code var != "value"}</li>
     *   <li>逻辑与：{@code cond1 && cond2}（多个条件用 && 连接）</li>
     *   <li>非空判断：非空字符串和非 "null" 字符串视为 true</li>
     * </ul>
     * </p>
     *
     * @param expr 条件表达式字符串
     * @return 表达式的布尔求值结果
     */
    private boolean evaluateCondition(String expr) {
        if (expr == null || expr.trim().isEmpty()) return false;
        String trimmed = expr.trim();
        if ("true".equalsIgnoreCase(trimmed)) return true;
        if ("false".equalsIgnoreCase(trimmed)) return false;
        String[] parts = trimmed.split("&&");
        for (String part : parts) {
            String p = part.trim();
            boolean partResult;
            if (p.contains("!=")) {
                String[] operands = p.split("!=", 2);
                partResult = !operands[0].trim().equals(operands[1].trim().replace("\"", ""));
            } else if (p.contains("==")) {
                String[] operands = p.split("==", 2);
                partResult = operands[0].trim().equals(operands[1].trim().replace("\"", ""));
            } else {
                partResult = !p.isEmpty() && !"null".equalsIgnoreCase(p);
            }
            if (!partResult) return false;
        }
        return true;
    }

    /**
     * 处理模板中的 ${variable} 变量占位符。
     * <p>
     * 扫描模板中的 ${...} 标记，从上下文中解析对应的值并替换。
     * 跳过内部标记 ${__else__} 和 ${__end__}。
     * </p>
     *
     * @param template 包含变量占位符的模板
     * @param context  上下文变量映射
     * @return 变量替换后的字符串
     */
    private String processPlaceholders(String template, Map<String, Object> context) {
        if (template == null) return null;
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < template.length()) {
            int ps = template.indexOf("${", i);
            if (ps < 0) {
                sb.append(template.substring(i));
                break;
            }
            int pe = template.indexOf("}", ps);
            if (pe < 0) {
                sb.append(template.substring(i));
                break;
            }
            String key = template.substring(ps + 2, pe);
            if (key.equals("__else__") || key.equals("__end__")) {
                sb.append(template, i, pe + 1);
                i = pe + 1;
                continue;
            }
            sb.append(template, i, ps);
            Object value = resolveValue(key, context);
            sb.append(value != null ? value.toString() : "");
            i = pe + 1;
        }
        return sb.toString();
    }

    /**
     * 从上下文中解析变量值，支持点号表达式（如 "col.javaType"）。
     * <p>
     * 如果 key 包含点号，则逐级解析：先从 context 获取第一级对象，
     * 再通过 {@link #getProperty} 逐层访问子属性。
     * </p>
     *
     * @param key     变量名或点号表达式
     * @param context 上下文变量映射
     * @return 解析后的值，未找到时返回 null
     */
    private Object resolveValue(String key, Map<String, Object> context) {
        if (key.contains(".")) {
            String[] parts = key.split("\\.");
            Object current = context.get(parts[0]);
            if (current == null) return null;
            for (int j = 1; j < parts.length; j++) {
                if (current == null) return null;
                current = getProperty(current, parts[j]);
            }
            return current;
        }
        return context.get(key);
    }

    /**
     * 获取对象的属性值。
     * <p>
     * 支持两种方式：
     * <ul>
     *   <li>Map 类型：直接通过 key 获取</li>
     *   <li>POJO 类型：先尝试 getXxx() 方法，再尝试 isXxx() 方法（反射调用）</li>
     * </ul>
     * </p>
     *
     * @param obj      目标对象（Map 或 POJO）
     * @param property 属性名
     * @return 属性值，无法获取时返回 null
     */
    private Object getProperty(Object obj, String property) {
        if (obj instanceof Map) {
            return ((Map<?, ?>) obj).get(property);
        }
        try {
            String getter = "get" + Character.toUpperCase(property.charAt(0)) + property.substring(1);
            Method method = obj.getClass().getMethod(getter);
            return method.invoke(obj);
        } catch (Exception e) {
            try {
                String isGetter = "is" + Character.toUpperCase(property.charAt(0)) + property.substring(1);
                Method method = obj.getClass().getMethod(isGetter);
                return method.invoke(obj);
            } catch (Exception e2) {
                return null;
            }
        }
    }
}
