package com.instancescale.common.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记公开 API 接口，表示该接口无需登录认证即可访问。
 *
 * <p>此注解用于标记对外公开的 API 端点，通常配合白名单机制使用，
 * 使得被标记的接口可以绕过用户登录校验和权限控制。</p>
 *
 * <p>可标注在以下位置：</p>
 * <ul>
 *     <li>类级别（{@link ElementType#TYPE}）：表示该控制器中所有方法都是公开 API</li>
 *     <li>方法级别（{@link ElementType#METHOD}）：表示仅该方法是公开 API</li>
 * </ul>
 *
 * <p>使用示例：</p>
 * <pre>
 * &#64;PublicApi
 * &#64;RestController
 * &#64;RequestMapping("/api/public")
 * public class PublicController {
 *     // 类中所有方法都是公开接口
 * }
 *
 * &#64;PublicApi
 * &#64;GetMapping("/health")
 * public ApiResult&lt;String&gt; healthCheck() {
 *     // 仅此方法是公开接口
 * }
 * </pre>
 *
 * <p><b>与其他注解的关系：</b></p>
 * <ul>
 *     <li>与 {@link RequireUserLogin} 互斥：公开接口不需要登录</li>
 *     <li>与 {@link RequireFunctionPermission} 互斥：公开接口不需要权限校验</li>
 *     <li>与 {@link PublicIdmApi} 和 {@link PublicAllApi} 类似，但语义上区分了调用来源</li>
 * </ul>
 *
 * <p><b>安全注意事项：</b></p>
 * <ul>
 *     <li>公开接口不应包含敏感数据或操作</li>
 *     <li>公开接口应做好限流和防刷措施</li>
 *     <li>公开接口应记录访问日志，便于监控和审计</li>
 *     <li>建议在网关层对公开接口进行白名单管理</li>
 * </ul>
 *
 * @author InstanceScale
 * @see com.instancescale.common.annotation.RequireUserLogin
 * @see com.instancescale.common.annotation.PublicIdmApi
 * @see com.instancescale.common.annotation.PublicAllApi
 */
@Documented
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface PublicApi {
}
