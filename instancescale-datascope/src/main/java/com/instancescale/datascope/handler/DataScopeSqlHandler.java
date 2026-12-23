package com.instancescale.datascope.handler;

import com.instancescale.common.context.UserContext;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.operators.relational.ExpressionList;
import net.sf.jsqlparser.expression.operators.relational.InExpression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import java.util.Set;

/**
 * 数据权限 SQL 处理器。
 * <p>
 * 根据用户的数据权限标识，动态构建 SQL WHERE 条件表达式，
 * 实现行级数据权限过滤。通常配合 {@link com.instancescale.datascope.annotation.DataScope} 注解使用。
 * </p>
 *
 * <p>处理逻辑:</p>
 * <ul>
 *     <li>用户拥有 {@code *} 或 {@code all} 权限 → 不追加过滤条件（可查看全部数据）</li>
 *     <li>用户没有权限标识 → 追加 {@code dept.id = -1}（无数据可查看）</li>
 *     <li>用户拥有具体部门 ID → 追加 {@code dept.id IN (1, 2, 3)} 条件</li>
 * </ul>
 *
 * @author InstanceScale
 */
public class DataScopeSqlHandler {

    /**
     * 根据数据权限规则和用户信息构建 SQL 过滤表达式。
     *
     * @param rule 数据权限规则（包含表别名等信息）
     * @param user 当前用户上下文（包含权限标识集合）
     * @return 构建的 JSQLParser Expression，返回 {@code null} 表示不过滤
     */
    public static Expression buildExpression(DataScopeRule rule, UserContext user) {
        // 空值检查：规则或用户为空则不过滤
        if (rule == null || user == null) {
            return null;
        }

        // 获取用户的权限标识集合
        Set<String> permissions = user.getPermissions();
        // 无权限标识时：追加 dept.id = -1，使查询结果为空
        // 这是一种安全的兜底策略，确保无权限用户看不到任何数据
        if (permissions == null || permissions.isEmpty()) {
            return new EqualsTo(new net.sf.jsqlparser.schema.Column(rule.deptAlias() + ".id"), new LongValue(-1));
        }

        // "*" 表示拥有全部数据权限，不追加过滤条件
        if (permissions.contains("*")) {
            return null;
        }

        // "all" 是 "*" 的别名，同样表示全部权限
        if (permissions.contains("all")) {
            return null;
        }

        // 构建 IN 表达式：dept.id IN (部门ID1, 部门ID2, ...)
        InExpression inExpression = new InExpression();
        // 设置左表达式为部门表的 ID 列（使用配置的别名）
        inExpression.setLeftExpression(new net.sf.jsqlparser.schema.Column(rule.deptAlias() + ".id"));
        ExpressionList expressionList = new ExpressionList();
        // 从权限标识集合中过滤出可转换为 Long 的值（即部门 ID）
        // 忽略非数字格式的权限标识（如 "*"、"all" 等）
        Expression[] deptIds = permissions.stream()
                .filter(p -> {
                    try {
                        Long.parseLong(p);
                        return true;
                    } catch (NumberFormatException e) {
                        return false;
                    }
                })
                .map(Long::parseLong)
                .map(LongValue::new)
                .toArray(Expression[]::new);
        // 没有任何可解析的部门 ID：兜底为无数据可见，避免生成非法 IN ()
        if (deptIds.length == 0) {
            return new EqualsTo(new net.sf.jsqlparser.schema.Column(rule.deptAlias() + ".id"), new LongValue(-1));
        }
        expressionList.addExpressions(deptIds);
        inExpression.setRightExpression(expressionList);
        return inExpression;
    }

    /**
     * 数据权限规则记录。
     *
     * @param deptAlias 部门表的 SQL 别名
     * @param userAlias 用户表的 SQL 别名
     * @param permission 权限标识
     */
    public record DataScopeRule(String deptAlias, String userAlias, String permission) {
    }
}
