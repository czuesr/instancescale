package com.instancescale.datascope.interceptor;

import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import com.instancescale.common.context.UserContext;
import com.instancescale.datascope.annotation.DataScope;
import com.instancescale.datascope.handler.DataScopeSqlHandler;
import net.sf.jsqlparser.expression.Expression;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;

import java.lang.reflect.Method;
import java.sql.SQLException;
import java.util.regex.Pattern;

/**
 * 数据权限 MyBatis-Plus 拦截器。
 * <p>
 * 实现 {@link InnerInterceptor}，在 SELECT 执行前根据 {@link DataScope} 追加过滤条件。
 * </p>
 */
public class DataScopeInnerInterceptor implements InnerInterceptor {

    private static final Pattern WHERE_PATTERN = Pattern.compile("\\bwhere\\b", Pattern.CASE_INSENSITIVE);

    @Override
    public void beforeQuery(Executor executor, MappedStatement ms, Object parameter, RowBounds rowBounds,
                            ResultHandler resultHandler, BoundSql boundSql) throws SQLException {
        applyDataScope(ms, boundSql, UserContext.get());
    }

    void applyDataScope(MappedStatement mappedStatement, BoundSql boundSql, UserContext user) {
        if (user == null || user.getPermissions() == null) {
            return;
        }

        DataScope dataScope = findDataScopeAnnotation(mappedStatement);
        if (dataScope == null) {
            return;
        }

        if (SqlCommandType.SELECT != mappedStatement.getSqlCommandType()) {
            return;
        }

        DataScopeSqlHandler.DataScopeRule rule = new DataScopeSqlHandler.DataScopeRule(
                dataScope.deptAlias(), dataScope.userAlias(), dataScope.permission());
        Expression expression = DataScopeSqlHandler.buildExpression(rule, user);
        if (expression == null) {
            return;
        }

        String originalSql = boundSql.getSql();
        String connector = WHERE_PATTERN.matcher(originalSql).find() ? " AND (" : " WHERE (";
        reflectSetSql(boundSql, originalSql + connector + expression + ")");
    }

    private DataScope findDataScopeAnnotation(MappedStatement mappedStatement) {
        try {
            String id = mappedStatement.getId();
            String className = id.substring(0, id.lastIndexOf('.'));
            String methodName = id.substring(id.lastIndexOf('.') + 1);
            Class<?> clazz = Class.forName(className);
            for (Method method : clazz.getMethods()) {
                if (method.getName().equals(methodName)) {
                    DataScope annotation = method.getAnnotation(DataScope.class);
                    if (annotation != null) {
                        return annotation;
                    }
                }
            }
        } catch (ClassNotFoundException ignored) {
            // Mapper interface not on this classloader
        }
        return null;
    }

    private void reflectSetSql(BoundSql boundSql, String sql) {
        try {
            java.lang.reflect.Field field = BoundSql.class.getDeclaredField("sql");
            field.setAccessible(true);
            field.set(boundSql, sql);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to apply data-scope SQL filter", e);
        }
    }
}
