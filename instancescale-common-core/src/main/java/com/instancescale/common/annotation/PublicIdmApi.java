package com.instancescale.common.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记 IDM（身份管理）公开 API 接口，表示该接口可被 IDM 系统调用而无需用户登录。
 *
 * <p>此注解专门用于标记需要被 IDM（Identity Management）系统调用的 API 端点，
 * 例如回调接口、同步接口等。与 {@link PublicApi} 类似，但语义上区分了调用来源。</p>
 *
 * <p>可标注在以下位置：</p>
 * <ul>
 *     <li>类级别（{@link ElementType#TYPE}）：表示该控制器所有方法都是 IDM 公开接口</li>
 *     <li>方法级别（{@link ElementType#METHOD}）：表示仅该方法是 IDM 公开接口</li>
 * </ul>
 *
 * <p>使用示例：</p>
 * <pre>
 * &#64;PublicIdmApi
 * &#64;RestController
 * &#64;RequestMapping("/idm/callback")
 * public class IdmCallbackController {
 *     // IDM 系统可调用的回调接口
 * }
 * </pre>
 *
 * <p><b>与其他注解的关系：</b></p>
 * <ul>
 *     <li>与 {@link PublicApi} 类似，但语义上区分了调用来源</li>
 *     <li>与 {@link PublicAllApi} 类似，但限定了调用来源为 IDM 系统</li>
 *     <li>与 {@link RequireUserLogin} 互斥：IDM 公开接口不需要登录</li>
 * </ul>
 *
 * <p><b>安全注意事项：</b></p>
 * <ul>
 *     <li>IDM 公开接口应验证调用来源的合法性（如 IP 白名单、签名验证等）</li>
 *     <li>IDM 公开接口应做好限流和防刷措施</li>
 *     <li>IDM 公开接口应记录访问日志，便于监控和审计</li>
 *     <li>IDM 回调接口应验证请求的完整性，防止篡改</li>
 * </ul>
 *
 * @author InstanceScale
 * @see com.instancescale.common.annotation.PublicApi
 * @see com.instancescale.common.annotation.PublicAllApi
 */
@Documented
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface PublicIdmApi {
}
