package com.instancescale.rocketmq.idempotent;

import com.instancescale.model.exception.InstanceScaleException;
import com.instancescale.rocketmq.annotation.Idempotent;
import com.instancescale.rocketmq.config.RocketMQProperties;
import com.instancescale.rocketmq.errorcode.MqErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;


import java.lang.reflect.Method;

/**
 * 幂等 AOP 切面
 * <p>
 * 通过 AOP 拦截 @Idempotent 注解的方法，自动完成幂等检查。
 * 基于 Redis 的分布式锁实现，保证同一消息在分布式环境下不被重复消费。
 * </p>
 *
 * <p>幂等流程：
 * <ol>
 *   <li>解析 SpEL 表达式获取幂等 key（默认使用 #message.messageId）</li>
 *   <li>尝试获取消费锁（tryMarkConsuming）</li>
 *   <li>获取成功：执行业务方法 -> 标记已消费（markConsumed）</li>
 *   <li>获取失败：判断是否已消费 -> 已消费则跳过/抛异常；消费中则抛出异常触发重试</li>
 *   <li>业务异常：释放锁（markFailed），允许消息重试消费</li>
 * </ol>
 * </p>
 *
 * <p>SpEL 表达式支持：
 * <ul>
 *   <li>#message.messageId - 使用消息的 messageId 作为幂等 key（默认）</li>
 *   <li>#message.body.orderId - 使用消息体中的业务字段</li>
 *   <li>#context.topic - 使用消息上下文中的字段</li>
 * </ul>
 * </p>
 */
@Slf4j
@Aspect
public class IdempotentAspect {

    private final IdempotentStrategy idempotentStrategy;
    private final RocketMQProperties properties;
    /** SpEL 表达式解析器 */
    private final ExpressionParser parser = new SpelExpressionParser();
    /** 参数名发现器（用于 SpEL 上下文绑定） */
    private final ParameterNameDiscoverer parameterNameDiscoverer = new DefaultParameterNameDiscoverer();

    public IdempotentAspect(IdempotentStrategy idempotentStrategy, RocketMQProperties properties) {
        this.idempotentStrategy = idempotentStrategy;
        this.properties = properties;
    }

    /**
     * AOP 环绕通知：拦截 @Idempotent 注解方法
     * <p>完整的幂等检查流程，包括锁获取、业务执行、状态标记。</p>
     *
     * <p>处理逻辑：
     * <ol>
     *   <li>解析 SpEL 表达式获取幂等 key</li>
     *   <li>获取过期时间配置（注解级 > 全局配置）</li>
     *   <li>尝试获取消费锁（tryMarkConsuming）</li>
     *   <li>获取失败：判断是否已消费 -> 已消费则跳过/抛异常；消费中则抛出异常触发重试</li>
     *   <li>获取成功：执行业务方法 -> 成功则标记已消费；失败则释放锁</li>
     * </ol>
     * </p>
     *
     * @param joinPoint  连接点
     * @param idempotent 幂等注解配置
     * @return 业务方法返回值
     * @throws Throwable 业务异常或幂等异常
     */
    @Around("@annotation(idempotent)")
    public Object around(ProceedingJoinPoint joinPoint, Idempotent idempotent) throws Throwable {
        // 1. 解析幂等 key
        String idempotentKey = parseKey(joinPoint, idempotent.keyExpression());
        if (idempotentKey == null || idempotentKey.isEmpty()) {
            log.warn("[幂等] 无法解析幂等 key，跳过幂等检查");
            return joinPoint.proceed();
        }

        // 2. 获取过期时间配置（注解级 > 全局配置）
        long expireSeconds = idempotent.expireSeconds() > 0
                ? idempotent.expireSeconds()
                : properties.getIdempotent().getExpireSeconds();
        long consumingExpireSeconds = idempotent.consumingExpireSeconds() > 0
                ? idempotent.consumingExpireSeconds()
                : properties.getIdempotent().getConsumingExpireSeconds();

        // 3. 尝试获取消费锁
        boolean acquired = idempotentStrategy.tryMarkConsuming(idempotentKey, consumingExpireSeconds);
        if (!acquired) {
            // 未获取锁：判断消息是否已消费
            if (idempotentStrategy.isConsumed(idempotentKey)) {
                log.info("[幂等] 消息已消费，跳过处理: key={}", idempotentKey);
                if (idempotent.throwOnDuplicate()) {
                    throw new InstanceScaleException(MqErrorCode.DUPLICATE_MESSAGE, "重复消息: " + idempotentKey);
                }
                return null;
            }
            // 消息正在消费中，抛出异常触发重试
            log.info("[幂等] 消息正在消费中，稍后重试: key={}", idempotentKey);
            throw new InstanceScaleException(MqErrorCode.IDEMPOTENT_CHECK_FAILED, "消息正在消费中: " + idempotentKey);
        }

        // 4. 获取锁成功，执行业务方法
        try {
            Object result = joinPoint.proceed();
            // 消费成功，标记为已消费
            idempotentStrategy.markConsumed(idempotentKey, expireSeconds);
            log.info("[幂等] 消息消费成功: key={}", idempotentKey);
            return result;
        } catch (Throwable e) {
            // 消费失败，释放锁（允许重试）
            idempotentStrategy.markFailed(idempotentKey);
            log.warn("[幂等] 消息消费失败，已释放锁: key={}", idempotentKey);
            throw e;
        }
    }

    /**
     * 解析 SpEL 表达式获取幂等 key
     * <p>将方法参数绑定到 SpEL 上下文，支持 #message、#context 等变量引用。</p>
     *
     * @param joinPoint    连接点
     * @param keyExpression SpEL 表达式
     * @return 解析后的幂等 key
     */
    private String parseKey(ProceedingJoinPoint joinPoint, String keyExpression) {
        try {
            MethodSignature signature = (MethodSignature) joinPoint.getSignature();
            Method method = signature.getMethod();
            Object[] args = joinPoint.getArgs();
            EvaluationContext context = createEvaluationContext(method, args, joinPoint.getTarget());
            Object value = parser.parseExpression(keyExpression).getValue(context);
            return value != null ? value.toString() : null;
        } catch (Exception e) {
            log.error("[幂等] 解析幂等 key 失败: expression=" + keyExpression + ", error=" + e, e);
            return null;
        }
    }

    /**
     * 创建 SpEL 评估上下文
     * <p>绑定方法参数到上下文，支持按参数名和位置引用。</p>
     *
     * @param method 方法
     * @param args   方法参数
     * @param target 目标对象
     * @return EvaluationContext
     */
    private EvaluationContext createEvaluationContext(Method method, Object[] args, Object target) {
        StandardEvaluationContext context = new StandardEvaluationContext(target);
        // 绑定方法参数名
        String[] paramNames = parameterNameDiscoverer.getParameterNames(method);
        if (paramNames != null) {
            for (int i = 0; i < paramNames.length; i++) {
                context.setVariable(paramNames[i], args[i]);
            }
        }
        // 快捷绑定：message = 第一个参数，context = 第二个参数
        if (args.length > 0) {
            context.setVariable("message", args[0]);
            if (args.length > 1) {
                context.setVariable("context", args[1]);
            }
        }
        return context;
    }
}
