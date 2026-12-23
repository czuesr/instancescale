package com.instancescale.common.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记需要用户登录才能访问的方法或类。
 *
 * <p>将此注解标注在 Controller 方法或类上，表示该接口/控制器需要用户已登录才能访问。
 * 配合 {@link com.instancescale.common.aspect.RequireUserLoginAspect} 切面使用，
 * 在方法执行前自动检查用户登录状态。</p>
 *
 * <p>使用示例：</p>
 * <pre>
 * &#64;RequireUserLogin
 * &#64;GetMapping("/user/info")
 * public ApiResult&lt;UserInfo&gt; getUserInfo() {
 *     // 仅登录用户可访问
 * }
 *
 * &#64;RequireUserLogin(message = "请先登录后再操作")
 * &#64;PostMapping("/user/submit")
 * public ApiResult&lt;Void&gt; submit() {
 *     // 自定义未登录提示信息
 * }
 * </pre>
 *
 * <p>支持的级别：</p>
 * <ul>
 *     <li>方法级别：仅当前方法需要登录校验</li>
 *     <li>类级别：类中所有方法都需要登录校验</li>
 * </ul>
 *
 * <p><b>与其他注解的关系：</b></p>
 * <ul>
 *     <li>与 {@link RequireFunctionPermission} 配合使用：先登录再校验权限</li>
 *     <li>与 {@link PublicApi} 互斥：公开接口不需要登录</li>
 *     <li>方法级别的注解优先于类级别的注解</li>
 * </ul>
 *
 * <p><b>安全说明：</b></p>
 * <ul>
 *     <li>此注解仅校验用户是否登录，不校验具体权限</li>
 *     <li>用户登录状态由 {@link com.instancescale.common.context.UserContext} 维护</li>
 *     <li>message 属性会返回给前端，不应包含敏感信息</li>
 * </ul>
 *
 * @author InstanceScale
 * @see com.instancescale.common.aspect.RequireUserLoginAspect
 * @see com.instancescale.common.context.UserContext
 * @see com.instancescale.common.web.intercepter.UserContextInterceptor
 */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireUserLogin {

    /**
     * 用户未登录时的提示信息。
     *
     * <p>当用户未登录时，此信息会通过 {@link com.instancescale.model.api.response.ApiResult} 返回给前端。
     * 默认值为 "用户未登录，请先登录"</p>
     *
     * <p><b>使用建议：</b></p>
     * <ul>
     *     <li>保持信息简洁明了，便于前端展示</li>
     *     <li>不要包含敏感信息（如系统内部标识、技术细节等）</li>
     *     <li>可以根据业务场景自定义提示，如 "请先登录后再操作"</li>
     * </ul>
     *
     * @return 自定义的未登录提示消息，默认为 "用户未登录，请先登录"
     */
    String message() default "用户未登录，请先登录";
}
