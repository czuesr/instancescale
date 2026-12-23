package com.instancescale.parametervalid.config;

import com.instancescale.parametervalid.aspect.NotNullFieldAspect;
import com.instancescale.parametervalid.aspect.ParameterValidationAspect;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import jakarta.validation.Validator;

/**
 * 参数校验自动配置类。
 * <p>
 * 通过 {@link AutoConfiguration} 注解声明为 Spring Boot 自动配置类，
 * 在类路径下存在相关依赖时自动注册以下 Bean：
 * <ul>
 *   <li>{@link ParameterValidationAspect} — 基于 JSR 380（Jakarta Validation）的参数校验切面</li>
 *   <li>{@link NotNullFieldAspect} — 基于 MyBatis-Plus 拦截的非空字段校验切面</li>
 * </ul>
 * 所有 Bean 均通过 {@link ConditionalOnMissingBean} 保护，允许用户自行覆盖默认实现。
 * </p>
 *
 * @author InstanceScale
 */
@AutoConfiguration
public class ValidatorConfig {

    /**
     * 创建参数校验切面 Bean。
     * <p>
     * 该切面会在标注了 {@code @ParameterValidation} 的方法执行前，
     * 对所有入参进行 Jakarta Validation 校验。
     * </p>
     *
     * @param validator Jakarta Validation 校验器，由 Spring 容器自动注入
     * @return {@link ParameterValidationAspect} 实例
     */
    @Bean
    @ConditionalOnMissingBean
    public ParameterValidationAspect parameterValidationAspect(Validator validator) {
        return new ParameterValidationAspect(validator);
    }

    /**
     * 创建非空字段校验切面 Bean。
     * <p>
     * 该切面拦截 MyBatis-Plus 的 insert/update 操作，
     * 对实体对象中标注了 {@code @NotNullField} 的字段进行非空校验。
     * </p>
     *
     * @return {@link NotNullFieldAspect} 实例
     */
    @Bean
    @ConditionalOnMissingBean
    public NotNullFieldAspect notNullFieldAspect() {
        return new NotNullFieldAspect();
    }
}
