package com.instancescale.tenant.handler;

import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;

/**
 * 默认租户行处理器。
 * <p>
 * 实现 MyBatis-Plus 的 {@link TenantLineHandler} 接口，
 * 提供多租户 SQL 自动过滤的默认实现。
 * 在执行 SQL 时自动追加租户 ID 条件，实现数据层面的租户隔离。
 * </p>
 *
 * <p>租户 ID 通过 {@link TenantIdProvider} 接口获取，
 * 可根据实际业务场景（如从 ThreadLocal、Token 等）获取当前登录用户的租户信息。</p>
 *
 * @author InstanceScale
 */
public class DefaultTenantLineHandler implements TenantLineHandler {

    /** 租户 ID 列名（如 "tenant_id"） */
    private final String tenantColumn;

    /** 租户 ID 提供者，用于获取当前请求的租户标识 */
    private final TenantIdProvider tenantIdProvider;

    /**
     * 构造方法。
     *
     * @param tenantColumn    租户 ID 对应的数据库列名
     * @param tenantIdProvider 租户 ID 提供者
     */
    public DefaultTenantLineHandler(String tenantColumn, TenantIdProvider tenantIdProvider) {
        this.tenantColumn = tenantColumn;
        this.tenantIdProvider = tenantIdProvider;
    }

    /**
     * 获取当前请求的租户 ID。
     * <p>返回的值将作为 SQL WHERE 条件追加到查询语句中。</p>
     *
     * @return 租户 ID 表达式
     */
    @Override
    public Expression getTenantId() {
        // 从 TenantIdProvider 获取当前请求的租户 ID
        // 将 long 类型转换为 JSQLParser 的 LongValue 表达式
        // 该值将被追加到 SQL WHERE 条件中作为租户过滤值
        return new LongValue(tenantIdProvider.getTenantId());
    }

    /**
     * 获取租户 ID 对应的数据库列名。
     *
     * @return 租户列名（如 "tenant_id"）
     */
    @Override
    public String getTenantIdColumn() {
        return tenantColumn;
    }

    /**
     * 判断指定表是否需要忽略租户过滤。
     * <p>某些公共表（如租户配置表）不需要添加租户条件，可通过此方法排除。</p>
     *
     * @param tableName 表名
     * @return {@code true} 表示忽略租户过滤，{@code false} 表示正常追加租户条件
     */
    @Override
    public boolean ignoreTable(String tableName) {
        // 委托给 TenantIdProvider 判断该表是否需要忽略租户过滤
        // 典型场景：系统配置表、租户管理表等公共表不参与租户隔离
        return tenantIdProvider.ignoreTable(tableName);
    }

    /**
     * 租户 ID 提供者接口。
     * <p>
     * 定义了获取当前租户 ID 和判断表是否需要忽略租户过滤的能力。
     * 实现类通常从 ThreadLocal、SecurityContext 等上下文中获取租户信息。
     * </p>
     */
    public interface TenantIdProvider {

        /**
         * 获取当前请求的租户 ID。
         *
         * @return 租户 ID（long 类型）
         */
        long getTenantId();

        /**
         * 判断指定表是否需要忽略租户过滤。
         * <p>默认返回 {@code false}，即所有表都追加租户条件。</p>
         *
         * @param tableName 表名
         * @return {@code true} 表示忽略租户过滤
         */
        default boolean ignoreTable(String tableName) {
            return false;
        }
    }
}
