package com.instancescale.parametervalid.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 非空字段校验注解。
 * <p>
 * 标注在实体类的字段上，表示该字段在 MyBatis-Plus 执行 insert/update 操作前
 * 必须不为 null。配合 {@link com.instancescale.parametervalid.aspect.NotNullFieldAspect}
 * 切面使用，在数据库操作前通过反射校验字段值。
 * </p>
 * <p>
 * 与 Jakarta Validation 的 {@code @NotNull} 不同，本注解专注于数据库写入前的防护，
 * 通过拦截 MyBatis-Plus 的 BaseMapper 方法实现，适用于需要在持久化层兜底的场景。
 * </p>
 * <p>
 * 使用示例：
 * <pre>
 * public class UserPO {
 *     {@literal @}NotNullField(message = "用户名不能为空")
 *     private String username;
 *
 *     {@literal @}NotNullField(message = "邮箱不能为空")
 *     private String email;
 * }
 * </pre>
 * </p>
 *
 * @author InstanceScale
 * @date 2026/5/28
 * @see com.instancescale.parametervalid.aspect.NotNullFieldAspect
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface NotNullField {

    /**
     * 校验失败时的错误提示消息。
     * <p>默认值为 "字段不能为null"，可通过注解属性自定义。</p>
     *
     * @return 错误提示消息
     */
    String message() default "字段不能为null";
}
