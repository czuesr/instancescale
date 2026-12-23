package com.instancescale.lock.config;

import com.instancescale.lock.config.ExpressionRootObject;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.expression.AnnotatedElementKey;
import org.springframework.context.expression.CachedExpressionEvaluator;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 自定义 SpEL 表达式求值器。
 * <p>
 * 继承 {@link CachedExpressionEvaluator}，提供 SpEL 表达式的缓存解析能力。
 * 主要用于分布式锁和防重复提交切面中，解析注解上的 SpEL 表达式，
 * 将方法参数动态绑定到表达式上下文中进行求值。
 * </p>
 *
 * <p>SpEL 表达式求值流程:</p>
 * <ol>
 *     <li>创建求值上下文，将目标对象和方法参数封装为 {@link ExpressionRootObject}</li>
 *     <li>通过 {@link ParameterNameDiscoverer} 发现方法参数名</li>
 *     <li>构建 {@link MethodBasedEvaluationContext}，使 SpEL 表达式可通过参数名访问参数值</li>
 *     <li>从缓存获取（或解析）表达式，并在上下文中执行求值</li>
 * </ol>
 *
 * <p>内部维护了两个缓存:</p>
 * <ul>
 *     <li>{@code conditionCache} - 缓存解析后的 Expression 对象，避免重复解析</li>
 *     <li>{@code targetMethodCache} - 缓存目标方法，避免重复通过 AOP 工具获取</li>
 * </ul>
 *
 * @param <T> 表达式求值结果的类型
 * @author InstanceScale
 * @see ExpressionRootObject
 * @see MethodBasedEvaluationContext
 */
public class CustomerEvaluator<T> extends CachedExpressionEvaluator {

    /**
     * 参数名发现器，用于发现方法参数名（内部有缓存机制）。
     * <p>
     * {@link DefaultParameterNameDiscoverer} 会尝试通过以下方式发现参数名:
     * <ul>
     *     <li>Java 8+ 的参数名反射</li>
     *     <li>Spring 的 ParameterNameDiscoverer</li>
     * </ul>
     * </p>
     */
    private final ParameterNameDiscoverer paramNameDiscoverer = new DefaultParameterNameDiscoverer();

    /**
     * SpEL 表达式缓存，Key 为表达式唯一标识，Value 为解析后的 Expression 对象。
     * <p>
     * 使用 {@link ConcurrentHashMap} 保证线程安全，
     * 初始容量为 64，可减少扩容开销。
     * </p>
     */
    private final Map<ExpressionKey, Expression> conditionCache = new ConcurrentHashMap<>(64);

    /**
     * 目标方法缓存，Key 为注解元素标识，Value 为对应的实际方法。
     * <p>
     * 缓存通过 {@link AopUtils#getMostSpecificMethod} 获取的方法，
     * 避免重复调用 AOP 工具方法，提高性能。
     * </p>
     */
    private final Map<AnnotatedElementKey, Method> targetMethodCache = new ConcurrentHashMap<>(64);

    /**
     * 创建 SpEL 表达式求值上下文。
     * <p>
     * 将目标对象和方法参数封装为 {@link ExpressionRootObject}，
     * 并构建基于方法的 {@link MethodBasedEvaluationContext}，
     * 使得 SpEL 表达式中可以通过 {@code #paramName} 访问方法参数。
     * </p>
     *
     * <p>求值上下文构建流程:</p>
     * <ol>
     *     <li>获取目标类上最具体的方法定义</li>
     *     <li>创建 {@link ExpressionRootObject}，封装目标对象和方法参数</li>
     *     <li>创建 {@link MethodBasedEvaluationContext}，绑定方法参数到上下文</li>
     * </ol>
     *
     * @param object      目标对象（即被代理的 Bean 实例）
     * @param targetClass 目标类
     * @param method      目标方法
     * @param args        方法调用参数
     * @return 表达式求值上下文
     */
    public EvaluationContext createEvaluationContext(Object object, Class<?> targetClass, Method method, Object[] args) {

        // 获取目标类上最具体的方法定义（带缓存）
        Method targetMethod = getTargetMethod(targetClass, method);
        // 创建根对象，封装目标对象和方法参数
        ExpressionRootObject root = new ExpressionRootObject(object, args);
        // 创建基于方法的求值上下文，使 SpEL 表达式可通过参数名访问参数值
        return new MethodBasedEvaluationContext(root, targetMethod, args, this.paramNameDiscoverer);
    }

    /**
     * 对指定的 SpEL 表达式进行求值。
     * <p>
     * 从缓存中获取（或解析）表达式，并在给定的求值上下文中执行，
     * 返回指定类型的结果。
     * </p>
     *
     * <p>求值流程:</p>
     * <ol>
     *     <li>从缓存获取（或解析）表达式对象</li>
     *     <li>在求值上下文中执行表达式</li>
     *     <li>将结果转换为指定类型返回</li>
     * </ol>
     *
     * @param conditionExpression SpEL 表达式字符串
     * @param elementKey          注解元素标识（用于缓存 Key）
     * @param evalContext         表达式求值上下文
     * @param clazz               期望的返回类型
     * @return 表达式求值结果
     */
    public T condition(String conditionExpression, AnnotatedElementKey elementKey, EvaluationContext evalContext, Class<T> clazz) {
        // 从缓存获取（或解析）表达式，并在求值上下文中执行
        return getExpression(this.conditionCache, elementKey, conditionExpression).getValue(evalContext, clazz);
    }

    /**
     * 获取目标方法（带缓存）。
     * <p>
     * 通过 {@link AopUtils#getMostSpecificMethod} 获取目标类上最具体的方法定义，
     * 并缓存结果以提高性能。
     * </p>
     *
     * <p>缓存机制:</p>
     * <ul>
     *     <li>使用 {@link AnnotatedElementKey} 作为缓存 Key</li>
     *     <li>如果缓存中不存在，通过 AOP 工具获取并缓存</li>
     *     <li>使用 {@link ConcurrentHashMap} 保证线程安全</li>
     * </ul>
     *
     * @param targetClass 目标类
     * @param method      原始方法
     * @return 目标类上最具体的方法
     */
    private Method getTargetMethod(Class<?> targetClass, Method method) {
        // 创建缓存 Key
        AnnotatedElementKey methodKey = new AnnotatedElementKey(method, targetClass);
        // 从缓存获取目标方法
        Method targetMethod = this.targetMethodCache.get(methodKey);
        if (targetMethod == null) {
            // 缓存未命中，通过 AOP 工具获取目标类上最具体的方法定义
            targetMethod = AopUtils.getMostSpecificMethod(method, targetClass);
            // 缓存结果
            this.targetMethodCache.put(methodKey, targetMethod);
        }
        return targetMethod;
    }
}
