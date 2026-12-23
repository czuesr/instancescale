package com.instancescale.common.config;

import com.instancescale.common.exception.GlobalExceptionHandler;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * 全局异常处理器自动配置类。
 *
 * <p>该配置类负责将 {@link GlobalExceptionHandler} 注册为 Spring Bean，
 * 用于统一处理应用程序中的各种异常，返回标准化的 API 响应格式。</p>
 *
 * <p>配置说明：</p>
 * <ul>
 *     <li>通过配置 {@code instancescale.common.exception.enabled=false} 可以禁用全局异常处理</li>
 *     <li>默认启用（matchIfMissing = true）</li>
 *     <li>使用 {@link ConditionalOnMissingBean} 确保只注册一个全局异常处理器，
 *         允许应用自定义覆盖默认实现</li>
 * </ul>
 *
 * <p><b>配置示例（application.yml）：</b></p>
 * <pre>
 * instancescale:
 *   common:
 *     exception:
 *       enabled: true  # 默认 true，设为 false 可禁用
 * </pre>
 *
 * <p><b>自定义覆盖：</b>应用可以在自己的配置类中定义 {@link GlobalExceptionHandler} 类型的 Bean，
 * 从而覆盖默认的异常处理逻辑。例如，可以添加自定义异常类型处理、修改错误码映射等。</p>
 *
 * <p><b>自动配置条件：</b></p>
 * <ul>
 *     <li>{@link ConditionalOnProperty}：通过配置属性控制是否启用</li>
 *     <li>{@link ConditionalOnMissingBean}：仅在容器中不存在同类型 Bean 时创建</li>
 * </ul>
 *
 * @author InstanceScale
 * @see com.instancescale.common.exception.GlobalExceptionHandler
 * @see com.instancescale.model.api.response.ApiResult
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "instancescale.common.exception", name = "enabled", havingValue = "true", matchIfMissing = true)
public class GlobalExceptionHandleConfig {

    /**
     * 注册全局异常处理器 Bean。
     *
     * <p>仅当容器中不存在 {@link GlobalExceptionHandler} 类型的 Bean 时才会创建，
     * 允许应用自定义异常处理逻辑。</p>
     *
     * <p><b>覆盖机制：</b>应用可以在自己的配置类中定义 {@link GlobalExceptionHandler} Bean，
     * 例如：</p>
     * <pre>
     * &#64;Configuration
     * public class MyExceptionConfig {
     *     &#64;Bean
     *     public GlobalExceptionHandler globalExceptionHandler() {
     *         return new CustomExceptionHandler();
     *     }
     * }
     * </pre>
     *
     * <p><b>异常处理范围：</b>注册的 {@link GlobalExceptionHandler} 会自动拦截所有 Controller 层抛出的异常，
     * 包括业务异常、参数校验异常、系统异常等，并返回统一的 {@link com.instancescale.model.api.response.ApiResult} 格式。</p>
     *
     * @return 新建的 {@link GlobalExceptionHandler} 实例
     * @see com.instancescale.common.exception.GlobalExceptionHandler
     */
    @Bean
    @ConditionalOnMissingBean
    public GlobalExceptionHandler globalExceptionHandler() {
        return new GlobalExceptionHandler();
    }
}
