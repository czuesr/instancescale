package com.instancescale.tenant.aspect;

import com.instancescale.tenant.annotation.IgnoreTenant;
import com.instancescale.tenant.handler.DefaultTenantLineHandler;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 忽略租户过滤切面。
 * <p>
 * 拦截所有标注了 {@link IgnoreTenant} 注解的方法，
 * 在方法执行前临时开启"忽略租户"状态，方法执行完毕后自动恢复原始状态。
 * 通过 {@link TenantIdStateHolder} 接口控制租户过滤的开关。
 * </p>
 *
 * <p>典型场景：管理员跨租户查询数据、系统级数据同步等。</p>
 *
 * @author InstanceScale
 */
@Aspect
public class IgnoreTenantAspect {

    /** 租户 ID 提供者，需同时实现 {@link TenantIdStateHolder} 以支持状态切换 */
    @Autowired
    private DefaultTenantLineHandler.TenantIdProvider tenantIdProvider;

    /**
     * 环绕通知：在方法执行前后切换租户忽略状态。
     * <p>
     * 利用 try-finally 机制确保状态的正确恢复：
     * </p>
     * <ol>
     *     <li>保存当前租户过滤状态</li>
     *     <li>设置忽略租户为 {@code true}</li>
     *     <li>执行目标方法</li>
     *     <li>在 finally 块中恢复原始状态</li>
     * </ol>
     *
     * @param point       AOP 连接点
     * @param ignoreTenant 注解实例（包含原因等信息）
     * @return 方法执行结果
     * @throws Throwable 方法执行过程中可能抛出的异常
     */
    @Around("@annotation(ignoreTenant)")
    public Object around(ProceedingJoinPoint point, IgnoreTenant ignoreTenant) throws Throwable {
        // 1. 保存当前租户忽略状态（支持嵌套调用）
        boolean originalState = tenantIdProvider instanceof TenantIdStateHolder holder ? holder.isIgnoreTenant() : false;
        try {
            // 2. 设置忽略租户状态为 true，使后续 SQL 不再追加租户条件
            if (tenantIdProvider instanceof TenantIdStateHolder holder) {
                holder.setIgnoreTenant(true);
            }
            // 3. 执行目标方法
            return point.proceed();
        } finally {
            // 4. 无论方法是否异常，都恢复原始租户忽略状态
            //    使用 try-finally 确保状态不会泄漏到其他线程或调用
            if (tenantIdProvider instanceof TenantIdStateHolder holder) {
                holder.setIgnoreTenant(originalState);
            }
        }
    }

    /**
     * 租户忽略状态持有者接口。
     * <p>
     * 实现此接口的 {@link DefaultTenantLineHandler.TenantIdProvider} 可以动态控制
     * 是否忽略租户过滤。通常配合 ThreadLocal 实现线程级别的状态管理。
     * </p>
     */
    public interface TenantIdStateHolder {
        /**
         * 查询当前是否处于忽略租户状态。
         *
         * @return {@code true} 表示当前忽略租户过滤
         */
        boolean isIgnoreTenant();

        /**
         * 设置忽略租户状态。
         *
         * @param ignore {@code true} 表示忽略租户过滤，{@code false} 表示恢复过滤
         */
        void setIgnoreTenant(boolean ignore);
    }
}
