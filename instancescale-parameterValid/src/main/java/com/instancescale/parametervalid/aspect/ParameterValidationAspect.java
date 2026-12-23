package com.instancescale.parametervalid.aspect;

import com.instancescale.model.errorcode.BaseErrorCode;
import com.instancescale.model.exception.InstanceScaleException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.core.annotation.Order;
import org.springframework.util.CollectionUtils;

import java.util.Set;

/**
 * 基于 Jakarta Validation（JSR 380）的参数校验切面。
 * <p>
 * 拦截所有标注了 {@link com.instancescale.parametervalid.annotation.ParameterValidation}
 * 注解的方法，在方法执行前对所有入参进行 Bean Validation 校验。
 * 校验失败时抛出 {@link InstanceScaleException}，错误码为 {@link BaseErrorCode#INVALID_PARAMETER}。
 * </p>
 * <p>
 * 登录校验 {@code @Order(1)} 先执行，本切面随后校验参数，分布式锁再进入业务。
 * </p>
 *
 * @author InstanceScale
 * @date 2026/3/19
 */
@Slf4j
@Aspect
@Order(5)
public class ParameterValidationAspect {

    /** Jakarta Validation 校验器实例 */
    private final Validator validator;

    /**
     * AOP 切入点定义：匹配所有标注了 {@code @ParameterValidation} 注解的方法。
     */
    @Pointcut(value = "@annotation(com.instancescale.parametervalid.annotation.ParameterValidation)")
    public void pointCut() {
        // 切入点声明，方法体为空
    }

    /**
     * 构造函数，注入校验器实例。
     *
     * @param validator Jakarta Validation 校验器，由 Spring 容器自动注入
     */
    public ParameterValidationAspect(Validator validator) {
        this.validator = validator;
    }

    /**
     * 环绕通知：在目标方法执行前进行入参校验。
     * <p>
     * 校验逻辑：
     * 1. 检查入参数组是否为空或包含 null 元素，若是则直接抛出异常
     * 2. 遍历每个非 null 入参，使用 Validator 进行约束校验
     * 3. 若存在校验违规，逐个抛出异常（取第一个违规信息）
     * 4. 校验通过后执行目标方法
     * </p>
     *
     * @param joinPoint AOP 连接点，包含目标方法信息和入参
     * @return 目标方法的返回值
     * @throws Throwable 目标方法可能抛出的任何异常，或校验失败时抛出的 {@link InstanceScaleException}
     */
    @Around("pointCut()")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        // 获取目标方法的所有入参
        Object[] args = joinPoint.getArgs();

        // 空参检查：如果入参数组为 null、空数组或包含任何 null 元素，则抛出参数无效异常
        if (args == null || args.length == 0 || ObjectUtils.anyNull(args)) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER.getErrorCode(), "None of the request args can be null.");
        }

        // 遍历每个入参，对其执行 Jakarta Validation 约束校验
        for (Object arg : args) {
            if (arg != null) {
                // 使用 Validator 对当前入参对象进行所有标注约束的校验
                Set<ConstraintViolation<Object>> constraintViolations = validator.validate(arg);
                if (!CollectionUtils.isEmpty(constraintViolations)) {
                    // 校验失败：取第一个违规信息并抛出异常
                    for (ConstraintViolation<Object> constraintViolation : constraintViolations) {
                        // 返回已插值的可读消息，避免把 {jakarta.validation...} 模板直接抛给调用方
                        throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER.getErrorCode(), constraintViolation.getMessage());
                    }
                }
            }
        }

        // 校验通过，执行目标方法并返回结果
        return joinPoint.proceed();
    }
}
