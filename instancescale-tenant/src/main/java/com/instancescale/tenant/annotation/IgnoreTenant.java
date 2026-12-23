package com.instancescale.tenant.annotation;

import java.lang.annotation.*;

/**
 * 忽略租户过滤注解。
 * <p>
 * 标注在方法上，表示该方法执行期间将临时关闭多租户 SQL 过滤，
 * 使得方法内的数据库查询不再自动追加租户条件。
 * 常用于跨租户数据查询、租户管理后台等需要访问全部数据的场景。
 * </p>
 *
 * <p>通过 {@link com.instancescale.tenant.aspect.IgnoreTenantAspect} 切面实现，
 * 利用 ThreadLocal 保存和恢复租户过滤状态，确保方法执行完毕后自动恢复。</p>
 *
 * <p>使用示例:</p>
 * <pre>
 * &#64;IgnoreTenant(reason = "管理员跨租户查询")
 * public List&lt;Order&gt; queryAllTenantOrders() { ... }
 * </pre>
 *
 * @author InstanceScale
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface IgnoreTenant {

    /**
     * 忽略租户过滤的原因说明（仅用于日志记录或审计）。
     *
     * @return 原因描述
     */
    String reason() default "";
}
