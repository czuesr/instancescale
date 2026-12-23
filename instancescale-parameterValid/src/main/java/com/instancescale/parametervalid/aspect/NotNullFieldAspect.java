package com.instancescale.parametervalid.aspect;

import com.instancescale.parametervalid.annotation.NotNullField;
import com.instancescale.model.errorcode.BaseErrorCode;
import com.instancescale.model.exception.InstanceScaleException;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * MyBatis-Plus 非空字段校验切面。
 * <p>
 * 拦截 MyBatis-Plus 的 {@code BaseMapper.insert} 和 {@code BaseMapper.update*} 方法，
 * 在执行数据库操作前，通过反射检查实体对象中标注了 {@link NotNullField} 注解的字段，
 * 若字段值为 null 则收集错误信息并统一抛出异常，防止非法数据写入数据库。
 * </p>
 * <p>
 * 校验逻辑支持继承层级：会沿父类向上遍历，确保父类中标注的字段也被校验。
 * </p>
 *
 * @author InstanceScale
 * @date 2026/5/28
 */
@Aspect
public class NotNullFieldAspect {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(NotNullFieldAspect.class);

    /**
     * AOP 切入点：拦截 MyBatis-Plus BaseMapper 的 insert 方法。
     * 匹配所有继承自 BaseMapper 的 Mapper 接口的 insert 方法。
     */
    @Pointcut("execution(* com.baomidou.mybatisplus.core.mapper.BaseMapper.insert(..))")
    public void mybatisInsert() {
        // 切入点声明
    }

    /**
     * AOP 切入点：拦截 MyBatis-Plus BaseMapper 的 update* 系列方法。
     * 包括 updateById、updateBatchById 等所有以 update 开头的方法。
     */
    @Pointcut("execution(* com.baomidou.mybatisplus.core.mapper.BaseMapper.update*(..))")
    public void mybatisUpdate() {
        // 切入点声明
    }

    /**
     * 环绕通知：在 MyBatis insert/update 操作执行前校验实体字段非空。
     * <p>
     * 遍历目标方法的所有入参，对每个非 null 的实体对象执行字段级非空校验。
     * 校验通过后才允许继续执行实际的数据库操作。
     * </p>
     *
     * @param joinPoint AOP 连接点，包含 MyBatis Mapper 方法信息和入参（通常为实体对象）
     * @return 目标方法的返回值（通常为受影响的行数）
     * @throws Throwable 目标方法可能抛出的异常，或字段校验失败时抛出的 {@link InstanceScaleException}
     */
    @Around("mybatisInsert() || mybatisUpdate()")
    public Object checkNotNullFieldBeforeDb(ProceedingJoinPoint joinPoint) throws Throwable {
        // 获取 Mapper 方法的入参（通常第一个参数为实体对象）
        Object[] args = joinPoint.getArgs();

        // 遍历所有入参，对非 null 对象执行字段非空校验
        for (Object arg : args) {
            if (arg != null) {
                log.debug("MyBatis 操作拦截，校验对象: {}", arg.getClass().getSimpleName());
                validateNotNullFields(arg);
            }
        }

        // 校验通过，继续执行实际的数据库操作
        return joinPoint.proceed();
    }

    /**
     * 校验对象中带有 {@link NotNullField} 注解的字段是否为 null。
     * <p>
     * 通过反射遍历对象的类及其所有父类（直到 Object 为止），
     * 对标注了 {@link NotNullField} 的字段提取值并判断是否为 null。
     * 所有校验失败的字段信息会被收集，最终统一抛出异常。
     * </p>
     *
     * @param obj 待校验的实体对象，通常为 MyBatis-Plus 操作的 PO 实体
     */
    private void validateNotNullFields(Object obj) {
        if (obj == null) {
            return;
        }

        // 获取对象的运行时类，用于反射遍历
        Class<?> clazz = obj.getClass();
        // 收集所有校验失败的错误消息
        List<String> errorMessages = new ArrayList<>();

        // 向上遍历类继承层级（不包含 Object 类）
        while (clazz != null && clazz != Object.class) {
            // 获取当前类声明的所有字段（不包含继承的字段，由循环处理）
            Field[] fields = clazz.getDeclaredFields();

            for (Field field : fields) {
                // 仅校验标注了 @NotNullField 注解的字段
                if (field.isAnnotationPresent(NotNullField.class)) {
                    // 突破 private 等访问修饰符限制
                    field.setAccessible(true);
                    try {
                        // 通过反射获取字段值
                        Object value = field.get(obj);
                        if (value == null) {
                            // 字段值为 null，获取注解中自定义的错误消息
                            NotNullField annotation = field.getAnnotation(NotNullField.class);
                            String message = annotation.message();
                            errorMessages.add(String.format("%s (字段: %s)", message, field.getName()));
                        }
                    } catch (IllegalAccessException e) {
                        log.error("校验字段失败: {}", field.getName(), e);
                        throw new RuntimeException("校验字段失败: " + field.getName(), e);
                    }
                }
            }

            // 移动到父类继续校验
            clazz = clazz.getSuperclass();
        }

        // 如果存在校验失败的字段，拼接所有错误信息并抛出异常
        if (!errorMessages.isEmpty()) {
            String fullMessage = String.join("; ", errorMessages);
            log.warn("非空字段校验失败: {}", fullMessage);
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, fullMessage);
        }
    }
}
