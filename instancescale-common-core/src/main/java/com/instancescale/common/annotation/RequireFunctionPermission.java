package com.instancescale.common.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记需要特定功能权限才能访问的方法。
 *
 * <p>将此注解标注在 Controller 方法上，表示该接口需要当前用户拥有指定的功能权限编码才能访问。
 * 配合 {@link com.instancescale.common.aspect.RequireFunctionPermissionAspect} 切面使用，
 * 在方法执行前自动检查用户是否拥有注解中指定的权限。</p>
 *
 * <p>使用示例：</p>
 * <pre>
 * &#64;RequireUserLogin
 * &#64;RequireFunctionPermission(permissionCode = "system:user:list")
 * &#64;GetMapping("/admin/users")
 * public ApiResult&lt;List&lt;User&gt;&gt; listUsers() {
 *     // 仅拥有 "system:user:list" 权限的用户可访问
 * }
 *
 * &#64;RequireFunctionPermission(permissionCode = "order:export", message = "您没有订单导出权限")
 * &#64;PostMapping("/order/export")
 * public ApiResult&lt;Void&gt; exportOrders() {
 *     // 自定义权限不足提示信息
 * }
 * </pre>
 *
 * <p><b>与其他注解的关系：</b></p>
 * <ul>
 *     <li>与 {@link RequireUserLogin} 配合使用：先登录再校验权限</li>
 *     <li>与 {@link PublicApi} 互斥：公开接口不需要权限校验</li>
 *     <li>方法级别的注解优先于类级别的注解</li>
 * </ul>
 *
 * <p><b>权限编码规范：</b></p>
 * <ul>
 *     <li>建议使用 "模块:资源:操作" 格式（如 "system:user:list"）</li>
 *     <li>权限编码应由权限管理系统统一管理</li>
 *     <li>权限编码应使用小写字母和冒号分隔</li>
 * </ul>
 *
 * <p><b>安全说明：</b></p>
 * <ul>
 *     <li>此注解依赖 {@link com.instancescale.common.context.UserContext} 中的权限集合</li>
 *     <li>权限集合应从可信来源加载，不应接受外部传入</li>
 *     <li>message 属性会返回给前端，不应包含敏感信息</li>
 *     <li>权限校验失败应记录审计日志</li>
 * </ul>
 *
 * @author InstanceScale
 * @see com.instancescale.common.aspect.RequireFunctionPermissionAspect
 * @see com.instancescale.common.context.UserContext
 * @see com.instancescale.common.enums.Logical
 */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireFunctionPermission {

    /**
     * 所需的功能权限编码。
     *
     * <p>指定用户必须拥有的功能权限编码，用于权限校验。
     * 权限编码应与用户 {@link com.instancescale.common.context.UserContext} 中的权限集合匹配。</p>
     *
     * <p><b>编码格式：</b>建议使用 "模块:资源:操作" 格式，例如：</p>
     * <ul>
     *     <li>"system:user:list" - 查看用户列表</li>
     *     <li>"system:user:create" - 创建用户</li>
     *     <li>"order:export" - 导出订单</li>
     * </ul>
     *
     * <p><b>注意事项：</b></p>
     * <ul>
     *     <li>此字段不应为空，否则权限校验将抛出参数异常</li>
     *     <li>权限编码应由权限管理系统统一管理，不应硬编码在业务代码中</li>
     *     <li>如果需要多个权限的逻辑组合，请参考 {@link com.instancescale.common.enums.Logical}</li>
     * </ul>
     *
     * @return 功能权限编码字符串，必须与用户权限集合中的编码匹配
     */
    String permissionCode() default  "";

    /**
     * 权限不足时的提示信息。
     *
     * <p>当用户没有所需权限时，此信息会通过 {@link com.instancescale.model.api.response.ApiResult} 返回给前端。
     * 默认值为 "权限不足"</p>
     *
     * <p><b>使用建议：</b></p>
     * <ul>
     *     <li>保持信息简洁明了，便于前端展示</li>
     *     <li>不要包含敏感信息（如系统内部标识、技术细节等）</li>
     *     <li>可以根据业务场景自定义提示，如 "您没有订单导出权限"</li>
     * </ul>
     *
     * @return 自定义的权限不足提示消息，默认为 "权限不足"
     */
    String message() default "权限不足";

}