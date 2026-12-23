package com.instancescale.parametervalid.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 参数校验注解。
 * <p>
 * 标注在方法上，表示该方法的入参需要进行 Jakarta Validation（JSR 380）校验。
 * 配合 {@link com.instancescale.parametervalid.aspect.ParameterValidationAspect} 切面使用，
 * 在方法执行前自动对所有入参执行 Bean Validation 约束校验。
 * </p>
 * <p>
 * 使用示例：
 * <pre>
 * {@literal @}ParameterValidation
 * public User createUser({@literal @}Valid @NotNull UserDTO dto) {
 *     // 入参将自动校验
 * }
 * </pre>
 * </p>
 *
 * @author InstanceScale
 * @see com.instancescale.parametervalid.aspect.ParameterValidationAspect
 */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface ParameterValidation {

}
