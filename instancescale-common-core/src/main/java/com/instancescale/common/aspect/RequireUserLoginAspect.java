package com.instancescale.common.aspect;

import com.instancescale.common.annotation.RequireUserLogin;
import com.instancescale.common.context.UserContext;
import com.instancescale.model.errorcode.BaseErrorCode;
import com.instancescale.model.exception.InstanceScaleException;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;

/**
 * 用户登录校验切面，用于拦截标注了 {@link RequireUserLogin} 注解的方法。
 *
 * <p>该切面在方法执行前检查当前线程是否已绑定有效的用户上下文，
 * 如果用户未登录则抛出 {@link InstanceScaleException} 业务异常，阻止方法执行。</p>
 *
 * <p>登录判定逻辑：</p>
 * <ul>
 *     <li>从 {@link UserContext} 获取当前线程绑定的用户上下文</li>
 *     <li>检查用户上下文不为空且用户编号不为空</li>
 *     <li>如果获取上下文过程中发生异常，视为未登录</li>
 * </ul>
 *
 * <p>支持自定义错误提示信息，通过 {@link RequireUserLogin#message()} 配置。</p>
 *
 * <p><b>AOP 执行流程：</b></p>
 * <ol>
 *     <li>拦截所有标注了 {@link RequireUserLogin} 注解的方法</li>
 *     <li>获取方法或类上的注解实例</li>
 *     <li>检查当前线程的 {@link UserContext} 是否有效</li>
 *     <li>未登录则抛出异常，已登录则继续执行原方法</li>
 * </ol>
 *
 * <p><b>与拦截器的配合：</b></p>
 * <ul>
 *     <li>{@link com.instancescale.common.web.intercepter.UserContextInterceptor} 负责从请求头解析用户信息并绑定到线程</li>
 *     <li>本切面负责校验用户是否已登录，即 {@link UserContext} 是否有效</li>
 *     <li>两者配合完成完整的用户身份认证流程</li>
 * </ul>
 *
 * <p><b>安全注意事项：</b></p>
 * <ul>
 *     <li>此切面仅校验用户是否登录，不校验具体权限</li>
 *     <li>如需校验功能权限，请使用 {@link RequireFunctionPermissionAspect}</li>
 *     <li>注解的 message 属性会返回给前端，不应包含敏感信息</li>
 * </ul>
 *
 * @author InstanceScale
 * @see com.instancescale.common.annotation.RequireUserLogin
 * @see com.instancescale.common.context.UserContext
 * @see com.instancescale.common.web.intercepter.UserContextInterceptor
 */
@Aspect
@Component
@Order(1)
public class RequireUserLoginAspect {

    private static final Logger log = LoggerFactory.getLogger(RequireUserLoginAspect.class);

    /** 默认构造函数 */
    public RequireUserLoginAspect() {
    }

    /**
     * 切入点定义：匹配所有标注了 {@link RequireUserLogin} 注解的方法。
     */
    @Pointcut("@annotation(com.instancescale.common.annotation.RequireUserLogin)")
    public void methodAnnotatedWithRequireLogin() {
    }

    /**
     * 环绕通知：在方法执行前校验用户登录状态。
     *
     * <p>执行流程：</p>
     * <ol>
     *     <li>获取方法或类上的 {@link RequireUserLogin} 注解</li>
     *     <li>检查用户是否已登录</li>
     *     <li>未登录则抛出异常，已登录则继续执行原方法</li>
     * </ol>
     *
     * <p><b>AOP 逻辑说明：</b></p>
     * <ul>
     *     <li>使用 {@link Around} 环绕通知，可以完全控制方法的执行</li>
     *     <li>如果注解不存在（理论上不会发生），也会继续执行原方法</li>
     *     <li>抛出的异常会被 {@link com.instancescale.common.exception.GlobalExceptionHandler} 捕获并处理</li>
     * </ul>
     *
     * <p><b>性能考虑：</b>注解查找使用 Spring 的 {@link AnnotationUtils}，
     * 支持注解继承和元注解，查找过程有缓存机制，性能开销较小。</p>
     *
     * @param joinPoint 连接点对象，代表被拦截的方法
     * @return 原方法的返回值
     * @throws Throwable 原方法或异常处理过程中可能抛出的异常
     */
    @Around("methodAnnotatedWithRequireLogin()")
    public Object checkLogin(ProceedingJoinPoint joinPoint) throws Throwable {
        // 获取 @RequireUserLogin 注解
        RequireUserLogin requireUserLogin = this.getRequireLoginAnnotation(joinPoint);
        // 如果注解存在且用户未登录，抛出未登录异常
        if (requireUserLogin != null && !this.isUserLoggedIn()) {
            // 优先使用注解中自定义的错误消息，否则使用默认错误码的消息
            String message = StringUtils.hasText(requireUserLogin.message()) ? requireUserLogin.message() : BaseErrorCode.USER_NOT_LOGIN.getErrorMsg();
            log.warn("用户未登录，拒绝访问: {}", joinPoint.getSignature().toShortString());
            throw new InstanceScaleException(BaseErrorCode.USER_NOT_LOGIN, message);
        } else {
            // 用户已登录，继续执行原方法
            return joinPoint.proceed();
        }
    }

    /**
     * 获取 {@link RequireUserLogin} 注解。
     *
     * <p>优先从方法上获取注解，如果方法上没有则从类上获取。
     * 支持注解的继承和合并。</p>
     *
     * <p><b>查找策略：</b></p>
     * <ul>
     *     <li>首先查找方法上的注解（最高优先级）</li>
     *     <li>如果方法上没有，查找类上的注解</li>
     *     <li>使用 {@link AnnotationUtils#findAnnotation} 支持注解继承</li>
     * </ul>
     *
     * @param joinPoint 连接点对象
     * @return {@link RequireUserLogin} 注解实例，若未找到则返回 null
     */
    private RequireUserLogin getRequireLoginAnnotation(ProceedingJoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        // 先尝试从方法上获取注解
        RequireUserLogin requireUserLogin = (RequireUserLogin) AnnotationUtils.findAnnotation(method, RequireUserLogin.class);
        // 方法上未找到则从类上获取
        if (requireUserLogin == null) {
            requireUserLogin = (RequireUserLogin) AnnotationUtils.findAnnotation(joinPoint.getTarget().getClass(), RequireUserLogin.class);
        }

        return requireUserLogin;
    }

    /**
     * 判断当前用户是否已登录。
     *
     * <p>判断标准：{@link UserContext} 不为空且用户编号（userNo）不为空。</p>
     *
     * <p><b>判定逻辑：</b></p>
     * <ul>
     *     <li>{@link UserContext#get()} 返回 null：未设置上下文，未登录</li>
     *     <li>{@link UserContext#getUserNo()} 为空：上下文不完整，未登录</li>
     *     <li>两者都不为空：用户已登录</li>
     * </ul>
     *
     * <p><b>异常处理：</b>如果获取上下文过程中发生异常（如 ThreadLocal 问题），
     * 会捕获异常并视为未登录，同时记录 debug 级别日志。</p>
     *
     * @return true 表示用户已登录，false 表示未登录或获取上下文失败
     */
    private boolean isUserLoggedIn() {
        try {
            UserContext userContext = UserContext.get();
            return userContext != null && StringUtils.hasText(userContext.getUserNo());
        } catch (Exception var2) {
            // 获取上下文失败时视为未登录
            log.debug("获取用户上下文失败: {}", var2.getMessage());
            return false;
        }
    }
}
