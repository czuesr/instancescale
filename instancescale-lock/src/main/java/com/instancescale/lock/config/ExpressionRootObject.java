package com.instancescale.lock.config;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * SpEL 表达式求值根对象。
 * <p>
 * 在 SpEL 表达式求值时作为根对象（root object），
 * 封装了目标对象实例和方法调用参数，使得 SpEL 表达式
 * 可以通过 {@code #paramName} 语法访问方法参数值。
 * </p>
 *
 * <p>使用场景:</p>
 * <ul>
 *     <li>分布式锁注解中的 Key 表达式求值</li>
 *     <li>防重复提交注解中的 Key 表达式求值</li>
 * </ul>
 *
 * <p>配合 {@link CustomerEvaluator} 使用，在 {@link org.springframework.context.expression.MethodBasedEvaluationContext}
 * 中作为表达式上下文的根对象。</p>
 *
 * <p>SpEL 表达式示例:</p>
 * <ul>
 *     <li>{@code #userId} - 访问 args 数组中的第一个参数</li>
 *     <li>{@code #user.id} - 访问参数对象的属性</li>
 *     <li>{@code "'order:' + #orderId"} - 字符串拼接生成复合 Key</li>
 * </ul>
 *
 * @author InstanceScale
 * @date 2026/3/22 23:35
 * @see CustomerEvaluator
 */
@Getter
@AllArgsConstructor
public class ExpressionRootObject {

    /**
     * 目标对象实例（即被代理的 Bean）。
     * <p>
     * 通过 {@code object} 可以在 SpEL 表达式中访问目标对象的属性和方法。
     * 例如: {@code #object.someMethod()} 或 {@code #object.someProperty}。
     * </p>
     */
    private final Object object;

    /**
     * 方法调用时传入的参数数组。
     * <p>
     * 通过 {@code args} 可以在 SpEL 表达式中访问方法参数。
     * Spring 的 {@link org.springframework.context.expression.MethodBasedEvaluationContext}
     * 会自动将参数名与参数值绑定，使 SpEL 表达式可通过 {@code #paramName} 语法访问。
     * </p>
     */
    private final Object[]  args;

}
