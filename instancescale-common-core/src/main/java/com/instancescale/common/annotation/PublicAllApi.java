package com.instancescale.common.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记全部公开的 API 接口，表示该接口可被任意来源访问，无需任何认证。
 *
 * <p>此注解是最高级别的公开标记，表示接口完全开放，不区分调用来源。
 * 与 {@link PublicApi} 和 {@link PublicIdmApi} 的区别在于，此注解表示接口对所有调用者开放。</p>
 *
 * <p>可标注在以下位置：</p>
 * <ul>
 *     <li>类级别（{@link ElementType#TYPE}）：表示该控制器所有方法都是全公开接口</li>
 *     <li>方法级别（{@link ElementType#METHOD}）：表示仅该方法是全公开接口</li>
 * </ul>
 *
 * <p>使用示例：</p>
 * <pre>
 * &#64;PublicAllApi
 * &#64;RestController
 * &#64;RequestMapping("/api/open")
 * public class OpenApiController {
 *     // 所有方法都完全公开
 * }
 * </pre>
 *
 * <p><b>与其他注解的关系：</b></p>
 * <ul>
 *     <li>与 {@link PublicApi} 类似，但语义上更开放，不区分调用来源</li>
 *     <li>与 {@link PublicIdmApi} 类似，但不限定调用来源</li>
 *     <li>与 {@link RequireUserLogin} 互斥：全公开接口不需要登录</li>
 *     <li>与 {@link RequireFunctionPermission} 互斥：全公开接口不需要权限校验</li>
 * </ul>
 *
 * <p><b>安全注意事项：</b></p>
 * <ul>
 *     <li>全公开接口不应包含敏感数据或操作</li>
 *     <li>全公开接口应做好限流和防刷措施</li>
 *     <li>全公开接口应记录访问日志，便于监控和审计</li>
 *     <li>建议仅在确实需要完全开放的接口上使用此注解</li>
 *     <li>全公开接口应考虑 CORS 配置，避免跨域安全问题</li>
 * </ul>
 *
 * @author InstanceScale
 * @see com.instancescale.common.annotation.PublicApi
 * @see com.instancescale.common.annotation.PublicIdmApi
 */
@Documented
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface PublicAllApi {
}
