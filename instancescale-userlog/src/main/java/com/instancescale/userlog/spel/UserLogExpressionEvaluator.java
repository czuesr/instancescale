package com.instancescale.userlog.spel;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.context.expression.BeanFactoryResolver;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.ParserContext;
import org.springframework.expression.common.LiteralExpression;
import org.springframework.expression.spel.standard.SpelExpressionParser;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 用户日志 SpEL 表达式求值器
 * ============================================================
 * 负责解析和求值 @UserLog 注解中的 SpEL 表达式。
 *
 * 支持的表达式类型：
 * 1. 普通字符串：直接作为字面量返回（如 "用户登录"）
 * 2. SpEL 表达式：引用方法参数、返回值、异常信息等
 *    - #result    : 方法返回值
 *    - #errorMsg  : 异常消息
 *    - #paramName : 方法参数（通过方法签名发现参数名）
 *    - @bean.method() : 调用 Spring Bean 方法
 * 3. 模板表达式：包含 #{...} 的模板语法
 *    - #{'用户 ' + #username + ' 登录系统'}
 *
 * 缓存机制：
 * 使用 ConcurrentHashMap 缓存已解析的 Expression 对象（key=表达式字符串），
 * 避免重复解析带来的性能开销。在高并发场景下，缓存命中率极高。
 *
 * 容错设计：
 * - 表达式解析失败时，回退为 LiteralExpression（字面量处理）
 * - 求值失败时，返回 null 而非抛出异常
 * - 非 SpEL 表达式（无 #、@、#{ 等标记）直接作为字面量返回
 *
 * @author instancescale
 */
@Slf4j
public class UserLogExpressionEvaluator {

    /** SpEL 表达式解析器（Spring 内置，线程安全） */
    private final SpelExpressionParser parser = new SpelExpressionParser();

    /** 方法参数名发现器，用于将 #paramName 映射到实际参数 */
    private final ParameterNameDiscoverer parameterNameDiscoverer = new DefaultParameterNameDiscoverer();

    /**
     * 表达式缓存（ConcurrentHashMap）
     * key: 表达式字符串
     * value: 解析后的 Expression 对象
     * 容量 64，足够应对常见的注解表达式数量
     */
    private final Map<String, Expression> expressionCache = new ConcurrentHashMap<>(64);

    /** Spring BeanFactory，用于支持表达式中 @beanName.method() 调用 */
    private final BeanFactory beanFactory;

    public UserLogExpressionEvaluator(BeanFactory beanFactory) {
        this.beanFactory = beanFactory;
    }

    /**
     * 通用表达式求值方法
     * 【核心流程】解析 SpEL 表达式并求值
     * 1. 创建求值上下文（绑定方法参数、返回值、异常信息到变量）
     * 2. 解析表达式（带缓存，避免重复解析）
     * 3. 执行求值，获取结果
     *
     * @param expression SpEL 表达式字符串（或字面量）
     * @param method     目标方法
     * @param args       方法入参
     * @param target     目标对象（this）
     * @param result     方法返回值（可能为 null）
     * @param errorMsg   异常消息（可能为 null）
     * @return 求值结果，失败或空表达式时返回 null
     */
    public Object evaluate(String expression, Method method, Object[] args, Object target, Object result, String errorMsg) {
        if (expression == null || expression.isEmpty()) {
            return null;
        }
        // 创建求值上下文：将 #paramName、#result、#errorMsg 绑定到 SpEL 变量
        EvaluationContext context = createEvaluationContext(method, args, target, result, errorMsg);
        // 解析表达式（带缓存）：区分字面量、SpEL 表达式、模板表达式 #{...}
        Expression exp = parseExpression(expression);
        try {
            // 执行求值：SpEL 引擎根据上下文变量和方法返回值计算结果
            return exp.getValue(context);
        } catch (Exception e) {
            // 【容错设计】求值失败不抛异常，返回 null，确保日志采集不影响业务
            log.warn("[UserLog] Failed to evaluate SpEL expression: {}, error: {}", expression, e.getMessage());
            return null;
        }
    }

    /**
     * 求值并转换为 String
     * 用于解析 @UserLog 的 desc、businessId、businessName 等字段
     */
    public String evaluateAsString(String expression, Method method, Object[] args, Object target, Object result, String errorMsg) {
        Object value = evaluate(expression, method, args, target, result, errorMsg);
        return value != null ? String.valueOf(value) : null;
    }

    /**
     * 求值并转换为 boolean
     * 用于解析 @UserLog 的 condition 条件表达式
     * Boolean 类型直接返回，其他非 null 值视为 true
     */
    public boolean evaluateAsBoolean(String expression, Method method, Object[] args, Object target, Object result, String errorMsg) {
        Object value = evaluate(expression, method, args, target, result, errorMsg);
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        return value != null;
    }

    /**
     * 求值并转换为 Map
     * 用于解析 @UserLog 的 extraData 扩展数据表达式
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> evaluateAsMap(String expression, Method method, Object[] args, Object target, Object result, String errorMsg) {
        Object value = evaluate(expression, method, args, target, result, errorMsg);
        if (value instanceof Map) {
            return (Map<String, Object>) value;
        }
        return null;
    }

    /**
     * 创建 SpEL 求值上下文
     * 继承 MethodBasedEvaluationContext，自动将方法参数名绑定到上下文变量。
     * 额外绑定：
     * - #result / #_ret : 方法返回值（双命名兼容不同习惯）
     * - #errorMsg / #_error : 异常消息
     * - @beanName : Spring Bean 引用（通过 BeanFactoryResolver）
     *
     * 上下文变量映射示例：
     *   @UserLog(condition = "#result != null && #result.success")
     *   // #result 会被替换为方法返回值，如 ApiResult.success=true
     */
    private EvaluationContext createEvaluationContext(Method method, Object[] args, Object target, Object result, String errorMsg) {
        // 自定义上下文：继承 MethodBasedEvaluationContext，支持 #paramName 引用方法参数
        UserLogEvaluationContext context = new UserLogEvaluationContext(target, method, args, parameterNameDiscoverer);
        if (beanFactory != null) {
            // 设置 Bean 解析器：允许 SpEL 表达式中调用 Spring Bean（如 @myService.getData()）
            context.setBeanResolver(new BeanFactoryResolver(beanFactory));
        }
        // 绑定返回值到 SpEL 变量 #result，用于条件判断（如 #result != null）
        context.setVariable("result", result);
        // 绑定异常消息到 SpEL 变量 #errorMsg，用于错误日志描述
        context.setVariable("errorMsg", errorMsg);
        // 别名绑定：#_ret 和 #_error 作为简写别名
        context.setVariable("_ret", result);
        context.setVariable("_error", errorMsg);
        return context;
    }

    /**
     * 解析表达式（带缓存）
     * 自动检测模板表达式（包含 #{...}）并使用模板解析模式。
     * 解析失败时回退为 LiteralExpression，确保不会抛出异常。
     */
    private Expression parseExpression(String expression) {
        // 【性能优化】使用 ConcurrentHashMap 缓存已解析的 Expression 对象
        // key: 表达式字符串，value: 解析后的 Expression 对象
        // computeIfAbsent 保证线程安全，同一表达式只解析一次
        return expressionCache.computeIfAbsent(expression, key -> {
            try {
                // 模板表达式检测：#{...} 前缀表示模板语法，如 #{'用户 ' + #username}
                if (key.contains(ParserContext.TEMPLATE_EXPRESSION.getExpressionPrefix())) {
                    return parser.parseExpression(key, ParserContext.TEMPLATE_EXPRESSION);
                }
                // 不含 SpEL 标记的中文/普通文本按字面量处理，避免把“修改用户信息”当成属性名
                if (!looksLikeSpel(key)) {
                    return new LiteralExpression(key);
                }
                // 普通 SpEL 表达式：如 #result != null、#orderId
                return parser.parseExpression(key);
            } catch (Exception ex) {
                // 【容错设计】非 SpEL 或解析失败，按字面量返回（如 "用户登录"）
                if (log.isDebugEnabled()) {
                    log.info("[UserLog] 非 SpEL 或解析失败，按字面量处理: {}", key, ex);
                }
                return new LiteralExpression(key);
            }
        });
    }

    static boolean looksLikeSpel(String expression) {
        return expression.contains("#")
                || expression.contains("'")
                || expression.contains("T(")
                || expression.contains("+")
                || expression.contains("==")
                || expression.contains("!=");
    }

    /**
     * 自定义求值上下文
     * 继承 MethodBasedEvaluationContext，使 SpEL 表达式可以通过参数名引用方法参数。
     * 例如：@UserLog(desc = "#username + ' 执行了操作'") 中 #username 会被替换为实际参数值。
     */
    private static class UserLogEvaluationContext extends MethodBasedEvaluationContext {

        public UserLogEvaluationContext(Object rootObject, Method method, Object[] arguments, ParameterNameDiscoverer parameterNameDiscoverer) {
            super(rootObject, method, arguments, parameterNameDiscoverer);
        }
    }
}
