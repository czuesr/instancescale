package com.instancescale.lock.aspect;

import com.instancescale.lock.annotation.DistributedLock;
import com.instancescale.lock.config.CustomerEvaluator;
import com.instancescale.model.errorcode.BaseErrorCode;
import com.instancescale.model.exception.InstanceScaleException;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.expression.AnnotatedElementKey;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.annotation.Order;
import org.springframework.expression.EvaluationContext;


import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

/**
 * 分布式锁切面。
 * <p>
 * 基于 Redisson 实现的 AOP 切面，拦截所有标注了 {@link DistributedLock} 注解的方法，
 * 在方法执行前自动获取分布式锁，执行完毕后释放锁，从而保护并发场景下的共享资源访问。
 * </p>
 *
 * <p>AOP 执行流程:</p>
 * <ol>
 *     <li>通过切入点表达式匹配标注了 {@link DistributedLock} 的方法</li>
 *     <li>获取方法上的注解信息，包括等待时间配置</li>
 *     <li>构建分布式锁的唯一 Key（由前缀 + 方法标识 + SpEL 动态值组成）</li>
 *     <li>通过 Redisson 客户端获取分布式锁</li>
 *     <li>锁获取成功则执行目标方法，失败则抛出异常</li>
 *     <li>在 finally 块中释放锁，确保异常情况下也能释放</li>
 * </ol>
 *
 * <p>锁的 Key 由三部分拼接而成：prefix + 全限定类名:方法名 + "::" + SpEL 表达式动态值。</p>
 *
 * @author InstanceScale
 * @date 2026/3/22 23:19
 * @see DistributedLock
 * @see CustomerEvaluator
 */
@Aspect
@Order(10)
public class DistributedLockAspect {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(DistributedLockAspect.class);

    /**
     * 锁 Key 的前缀，用于区分不同业务模块。
     * <p>
     * 例如: "dl:" 表示分布式锁，"pd:" 表示防重复提交锁。
     * 前缀通过配置 {@code spring.redis.key.prefix.distributedLock} 注入。
     * </p>
     */
    private final String prefix;

    /**
     * Redisson 客户端，用于获取分布式锁。
     * <p>
     * Redisson 是 Redis 的 Java 分布式锁客户端，提供了看门狗机制、
     * 可重入锁、公平锁等多种分布式锁实现。
     * </p>
     */
    private final RedissonClient redissonClient;

    /**
     * SpEL 表达式求值器，用于解析注解中的动态 Key 表达式。
     * <p>
     * 支持通过 {@code #paramName} 语法访问方法参数，
     * 并将表达式求值结果转换为字符串作为锁 Key 的一部分。
     * </p>
     */
    private final CustomerEvaluator<String> evaluator = new CustomerEvaluator<>();

    /**
     * 构造方法，注入锁 Key 前缀和 Redisson 客户端。
     *
     * @param prefix         锁 Key 前缀，用于区分不同业务模块
     * @param redissonClient Redisson 分布式客户端，用于操作 Redis 分布式锁
     */
    public DistributedLockAspect(String prefix, RedissonClient redissonClient) {
        this.prefix = prefix;
        this.redissonClient = redissonClient;
    }

    /**
     * 切入点：匹配所有被 {@link DistributedLock} 注解标记的方法。
     * <p>
     * 使用 @annotation 切入点表达式，仅匹配方法级别的注解。
     * 当方法被调用时，AOP 框架会拦截该调用并执行环绕通知。
     * </p>
     */
    @Pointcut("@annotation(com.instancescale.lock.annotation.DistributedLock)")
    public void pointCut() {
    }

    /**
     * 环绕通知：在方法执行前获取分布式锁，执行完毕后释放锁。
     * <p>
     * 执行流程:
     * <ol>
     *     <li>获取方法上的 {@link DistributedLock} 注解</li>
     *     <li>如果注解不存在，直接执行目标方法（防御性编程）</li>
     *     <li>构建锁的唯一 Key</li>
     *     <li>通过 Redisson 获取分布式锁</li>
     *     <li>锁获取失败则抛出 {@link InstanceScaleException} 异常</li>
     *     <li>锁获取成功则执行目标方法</li>
     *     <li>在 finally 块中释放锁</li>
     * </ol>
     * </p>
     *
     * @param joinPoint AOP 连接点，包含目标方法、参数等信息
     * @return 方法执行结果
     * @throws Throwable 方法执行过程中可能抛出的异常
     */
    @Around("pointCut()")
    public Object doAround(ProceedingJoinPoint joinPoint) throws Throwable {
        RLock lock = null;
        try {
            // 获取方法签名和注解信息
            MethodSignature methodSignature = (MethodSignature) joinPoint.getSignature();
            DistributedLock distributedLock = methodSignature.getMethod().getAnnotation(DistributedLock.class);

            // 防御性检查：如果注解不存在，直接执行方法
            if (distributedLock == null) {
                return joinPoint.proceed();
            }

            // 构建分布式锁的唯一 Key
            String lockKey = getLockKey(joinPoint);
            // 通过 Redisson 获取锁实例
            lock = redissonClient.getLock(lockKey);

            // 尝试获取锁，指定等待时间（秒）
            // 如果获取失败，抛出业务异常
            if (!lock.tryLock(distributedLock.waitTime(), TimeUnit.SECONDS)) {
                throw new InstanceScaleException(BaseErrorCode.SERVICE_ERROR.getErrorCode(), BaseErrorCode.SERVICE_ERROR.getErrorMsg());
            }

            // 锁获取成功，执行目标方法
            return joinPoint.proceed();
        } catch (Exception e) {
            // 记录异常日志并重新抛出
            log.error(e.getMessage(), e);
            throw e;
        } finally {
            // 确保在 finally 块中释放锁，避免死锁
            // 检查条件：锁存在 && 锁被锁定 && 锁被当前线程持有
            if (lock != null && lock.isLocked() && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 构建分布式锁的 Key。
     * <p>
     * Key 格式: {@code prefix + 全限定类名:方法名 + "::" + SpEL表达式动态值}
     * </p>
     *
     * <p>Key 构建流程:</p>
     * <ol>
     *     <li>获取方法签名和注解信息</li>
     *     <li>拼接静态部分：前缀 + 类名 + 方法名</li>
     *     <li>通过 SpEL 表达式解析动态部分</li>
     *     <li>拼接静态部分和动态部分，生成完整的锁 Key</li>
     * </ol>
     *
     * <p>示例 Key: {@code "dl:com.example.OrderService:processOrder::12345"}</p>
     *
     * @param joinPoint AOP 连接点
     * @return 拼接后的锁 Key
     */
    private String getLockKey(ProceedingJoinPoint joinPoint) {
        MethodSignature methodSignature = (MethodSignature) joinPoint.getSignature();
        Method method = methodSignature.getMethod();

        // 获取注解信息（支持通过 AnnotationUtils 查找父类或接口上的注解）
        DistributedLock distributedLock = (DistributedLock) AnnotationUtils.findAnnotation(method, DistributedLock.class);

        // 构建锁 Key 的静态部分：前缀 + 全限定类名 + 方法名
        String keyPrefix = this.prefix + joinPoint.getTarget().getClass().getName() + ":" + method.getName();

        // 通过 SpEL 表达式解析动态值部分
        String dynamicValue = this.getValue(
                joinPoint.getTarget(),
                joinPoint.getArgs(),
                joinPoint.getTarget().getClass(),
                method,
                distributedLock.key()
        );

        // 拼接完整 Key：静态部分 + "::" + 动态值
        return keyPrefix + "::" + dynamicValue;
    }

    /**
     * 根据 SpEL 表达式解析参数值。
     * <p>
     * 将注解中的 SpEL 表达式字符串解析为实际的参数值。
     * 支持通过 {@code #paramName} 语法访问方法参数。
     * </p>
     *
     * <p>解析流程:</p>
     * <ol>
     *     <li>检查方法参数是否为空</li>
     *     <li>创建 SpEL 求值上下文，绑定方法参数</li>
     *     <li>执行 SpEL 表达式求值</li>
     *     <li>将求值结果转换为字符串返回</li>
     * </ol>
     *
     * @param object    目标对象（即被代理的 Bean 实例）
     * @param args      方法调用参数
     * @param clazz     目标类
     * @param method    目标方法
     * @param condition SpEL 表达式字符串
     * @return SpEL 表达式求值结果（转为字符串）
     */
    private String getValue(Object object, Object[] args, Class<?> clazz, Method method, String condition) {
        if (args == null) {
            return null;
        } else {
            // 创建 SpEL 求值上下文，将方法参数绑定到上下文中
            EvaluationContext evaluationContext = this.evaluator.createEvaluationContext(object, clazz, method, args);
            // 创建注解元素标识，用于缓存表达式解析结果
            AnnotatedElementKey methodKey = new AnnotatedElementKey(method, clazz);
            // 执行 SpEL 表达式求值，返回字符串结果
            return (String) this.evaluator.condition(condition, methodKey, evaluationContext, String.class);
        }
    }
}