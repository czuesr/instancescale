package com.instancescale.tenant.handler;

import com.instancescale.tenant.aspect.IgnoreTenantAspect;

/**
 * 基于 ThreadLocal 的默认租户提供者。
 * <p>
 * 支持 {@link IgnoreTenantAspect.TenantIdStateHolder}，使 {@code @IgnoreTenant} 生效。
 * 启用多租户后，业务必须在请求入口调用 {@link #setTenantId(long)} 绑定租户，
 * 并在请求结束时调用 {@link #clear()}。
 * </p>
 */
public class ThreadLocalTenantIdProvider
        implements DefaultTenantLineHandler.TenantIdProvider, IgnoreTenantAspect.TenantIdStateHolder {

    private final ThreadLocal<Long> tenantId = new ThreadLocal<>();
    private final ThreadLocal<Boolean> ignoreTenant = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @Override
    public long getTenantId() {
        Long id = tenantId.get();
        if (id == null) {
            throw new IllegalStateException(
                    "Tenant ID is not bound. Call ThreadLocalTenantIdProvider.setTenantId(...) "
                            + "before database access, or provide a custom TenantIdProvider bean.");
        }
        return id;
    }

    /**
     * 绑定当前线程的租户 ID。
     */
    public void setTenantId(long id) {
        tenantId.set(id);
    }

    /**
     * 清理当前线程的租户状态，避免线程池复用泄漏。
     */
    public void clear() {
        tenantId.remove();
        ignoreTenant.remove();
    }

    @Override
    public boolean ignoreTable(String tableName) {
        return Boolean.TRUE.equals(ignoreTenant.get());
    }

    @Override
    public boolean isIgnoreTenant() {
        return Boolean.TRUE.equals(ignoreTenant.get());
    }

    @Override
    public void setIgnoreTenant(boolean ignore) {
        ignoreTenant.set(ignore);
    }
}
