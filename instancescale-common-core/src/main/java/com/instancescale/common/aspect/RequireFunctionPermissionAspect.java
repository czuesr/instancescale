package com.instancescale.common.aspect;

import com.instancescale.common.annotation.RequireFunctionPermission;
import com.instancescale.common.context.UserContext;
import com.instancescale.common.utils.AssertUtil;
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
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;

/**
 * 功能权限校验切面，用于拦截标注了 {@link RequireFunctionPermission} 注解的方法。
 *
 * <p>该切面在方法执行前检查当前用户是否拥有指定的功能权限编码，
 * 如果用户无权限则抛出 {@link InstanceScaleException} 业务异常，阻止方法执行。</p>
 *
 * <p>权限校验逻辑：</p>
 * <ul>
 *     <li>校验注解中的功能编码（permissionCode）不为空</li>
 *     <li>校验用户已登录（UserContext 存在且有效）</li>
 *     <li>检查用户权限集合中是否包含所需的功能编码</li>
 * </ul>
 *
 * <p>支持自定义错误提示信息，通过 {@link RequireFunctionPermission#message()} 配置。</p>
 *
 * <p><b>AOP 执行流程：</b></p>
 * <ol>
 *     <li>拦截所有标注了 {@link RequireFunctionPermission} 注解的方法</li>
 *     <li>获取方法或类上的注解实例</li>
 *     <li>校验功能编码不为空</li>
 *     <li>校验用户已登录</li>
 *     <li>检查用户权限集合中是否包含所需的功能编码</li>
 *     <li>无权限则抛出异常，有权限则继续执行原方法</li>
 * </ol>
 *
 * <p><b>与 RequireUserLoginAspect 的区别：</b></p>
 * <ul>
 *     <li>RequireUserLoginAspect：仅校验用户是否登录，不校验具体权限</li>
 *     <li>RequireFunctionPermissionAspect：校验用户是否拥有特定功能权限</li>
 *     <li>通常需要先登录（@RequireUserLogin）再校验权限（@RequireFunctionPermission）</li>
 * </ul>
 *
 * <p><b>安全注意事项：</b></p>
 * <ul>
 *     <li>权限编码应由权限管理系统统一管理，不应硬编码在业务代码中</li>
 *     <li>注解的 message 属性会返回给前端，不应包含敏感信息</li>
 *     <li>权限校验失败应记录审计日志，便于追踪越权访问</li>
 * </ul>
 *
 * @author InstanceScale
 * @see com.instancescale.common.annotation.RequireFunctionPermission
 * @see com.instancescale.common.context.UserContext
 * @see com.instancescale.common.utils.AssertUtil
 */
@Aspect
@Component
public class RequireFunctionPermissionAspect {

    private static final Logger log = LoggerFactory.getLogger(RequireFunctionPermissionAspect.class);

    /** 默认构造函数 */
    public RequireFunctionPermissionAspect() {
    }

    /**
     * 切入点定义：匹配所有标注了 {@link RequireFunctionPermission} 注解的方法。
     */
    @Pointcut("@annotation(com.instancescale.common.annotation.RequireFunctionPermission)")
    public void methodAnnotatedWithRequireLogin() {
    }

    /**
     * 环绕通知：在方法执行前校验用户的功能权限。
     *
     * <p>执行流程：</p>
     * <ol>
     *     <li>获取方法或类上的 {@link RequireFunctionPermission} 注解</li>
     *     <li>检查当前用户是否拥有注解中指定的功能权限</li>
     *     <li>无权限则抛出异常，有权限则继续执行原方法</li>
     * </ol>
     *
     * <p><b>AOP 逻辑说明：</b></p>
     * <ul>
     *     <li>使用 {@link Around} 环绕通知，可以完全控制方法的执行</li>
     *     <li>权限校验失败时抛出的异常会被 {@link com.instancescale.common.exception.GlobalExceptionHandler} 捕获并处理</li>
     *     <li>权限校验通过后，会继续执行原方法</li>
     * </ul>
     *
     * <p><b>性能考虑：</b>权限校验涉及 {@link UserContext} 的 ThreadLocal 访问和集合操作，
     * 性能开销较小。但建议在权限集合较大时使用 HashSet 而非 List。</p>
     *
     * @param joinPoint 连接点对象，代表被拦截的方法
     * @return 原方法的返回值
     * @throws Throwable 原方法或异常处理过程中可能抛出的异常
     */
    @Around("methodAnnotatedWithRequireLogin()")
    public Object checkLogin(ProceedingJoinPoint joinPoint) throws Throwable {
        // 获取功能权限注解
        RequireFunctionPermission requireFunctionPermission = this.getRequireFunctionPermission(joinPoint);
        // 如果注解存在且用户没有对应权限，抛出权限不足异常
        if (requireFunctionPermission != null && !this.hasFunctionPermission(requireFunctionPermission.permissionCode())) {
            String message = StringUtils.hasText(requireFunctionPermission.message()) ? requireFunctionPermission.message() : BaseErrorCode.ACCESS_DENIED_BY_FUNCTION_CODE.getErrorMsg();
            throw new InstanceScaleException(BaseErrorCode.ACCESS_DENIED_BY_FUNCTION_CODE, message);
        } else {
            // 有权限，继续执行原方法
            return joinPoint.proceed();
        }
    }

    /**
     * 获取 {@link RequireFunctionPermission} 注解。
     *
     * <p>优先从方法上获取注解，如果方法上没有则从类上获取。</p>
     *
     * <p><b>查找策略：</b></p>
     * <ul>
     *     <li>首先查找方法上的注解（最高优先级）</li>
     *     <li>如果方法上没有，查找类上的注解</li>
     *     <li>使用 {@link AnnotationUtils#findAnnotation} 支持注解继承</li>
     * </ul>
     *
     * @param joinPoint 连接点对象
     * @return {@link RequireFunctionPermission} 注解实例，若未找到则返回 null
     */
    private RequireFunctionPermission getRequireFunctionPermission(ProceedingJoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        // 先从方法上获取注解
        RequireFunctionPermission requireFunctionPermission = (RequireFunctionPermission) AnnotationUtils.findAnnotation(method, RequireFunctionPermission.class);
        // 方法上未找到则从类上获取
        if (requireFunctionPermission == null) {
            requireFunctionPermission = (RequireFunctionPermission) AnnotationUtils.findAnnotation(joinPoint.getTarget().getClass(), RequireFunctionPermission.class);
        }

        return requireFunctionPermission;
    }

    /**
     * 检查当前用户是否拥有指定的功能权限。
     *
     * <p>校验步骤：</p>
     * <ol>
     *     <li>验证功能编码不为空</li>
     *     <li>验证用户已登录（UserContext 存在）</li>
     *     <li>检查用户权限集合是否包含指定的功能编码</li>
     * </ol>
     *
     * <p><b>校验逻辑：</b></p>
     * <ul>
     *     <li>功能编码为空时抛出参数异常（不应发生，属于编码错误）</li>
     *     <li>用户未登录时抛出未登录异常（应先使用 @RequireUserLogin）</li>
     *     <li>用户权限集合为空或不包含所需编码时返回 false</li>
     * </ul>
     *
     * <p><b>安全注意事项：</b></p>
     * <ul>
     *     <li>权限编码应使用统一的命名规范（如 "模块:资源:操作"）</li>
     *     <li>权限校验应基于可信的权限集合，不应接受外部传入的权限</li>
     *     <li>权限校验失败应记录审计日志</li>
     * </ul>
     *
     * @param functionCode 功能权限编码
     * @return true 表示用户拥有该功能权限，false 表示没有
     */
    private boolean hasFunctionPermission(String functionCode) {
        // 校验功能编码不为空
        AssertUtil.notBlank(functionCode, BaseErrorCode.INVALID_PARAMETER, "功能编码不能为空");
        // 获取当前用户上下文
        UserContext userContext = UserContext.get();
        // 校验用户已登录
        AssertUtil.notNull(userContext, BaseErrorCode.USER_NOT_LOGIN, "用户未登录，请先登录");
        // 检查权限集合中是否包含所需的功能编码
        return !CollectionUtils.isEmpty(userContext.getPermissions()) && userContext.getPermissions().contains(functionCode);
    }
}
