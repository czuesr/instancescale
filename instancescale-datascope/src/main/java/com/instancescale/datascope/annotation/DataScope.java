package com.instancescale.datascope.annotation;

import java.lang.annotation.*;

/**
 * 数据权限过滤注解。
 * <p>
 * 标注在方法上，用于声明该方法的数据权限过滤规则。
 * 在执行 SQL 查询时，切面会根据当前用户拥有的权限标识，
 * 自动拼接数据范围过滤条件（如部门 ID 范围），实现行级数据权限控制。
 * </p>
 *
 * <p>支持的权限标识:</p>
 * <ul>
 *     <li>{@code *} - 全部数据权限</li>
 *     <li>{@code all} - 全部数据权限（别名）</li>
 *     <li>数字字符串 - 具体的部门 ID 列表</li>
 * </ul>
 *
 * @author InstanceScale
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface DataScope {

    /**
     * 部门表的 SQL 别名。
     * <p>用于在生成 WHERE 条件时引用部门 ID 列，默认别名为 "d"。</p>
     *
     * @return 部门表别名
     */
    String deptAlias() default "d";

    /**
     * 用户表的 SQL 别名。
     * <p>用于在生成 WHERE 条件时引用用户相关列，默认别名为 "u"。</p>
     *
     * @return 用户表别名
     */
    String userAlias() default "u";

    /**
     * 权限标识。
     * <p>用于指定当前方法需要的数据权限类型，可结合业务逻辑动态生成。</p>
     *
     * @return 权限标识字符串
     */
    String permission() default "";
}
