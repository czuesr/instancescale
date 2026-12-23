package com.instancescale.model.handler;

import com.instancescale.model.inter.BaseStringEnum;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Objects;

/**
 * 字符串类型枚举的 MyBatis TypeHandler 抽象基类。
 * <p>
 * 实现了 {@link BaseStringEnum} 接口的枚举值与数据库 String 类型字段之间的双向转换：
 * <ul>
 *   <li><b>Java → 数据库</b>：将枚举对象转换为其对应的字符串值（{@code getValue()}）写入数据库</li>
 *   <li><b>数据库 → Java</b>：从数据库读取字符串值，匹配对应的枚举常量返回</li>
 * </ul>
 * </p>
 *
 * <h3>使用方式：</h3>
 * <pre>{@code
 * // 1. 定义实现 BaseStringEnum 接口的枚举
 * public enum StatusEnum implements BaseStringEnum {
 *     ACTIVE("active", "激活"),
 *     INACTIVE("inactive", "未激活");
 *
 *     private final String value;
 *     private final String label;
 *     // ... 构造方法和 getValue() 实现
 * }
 *
 * // 2. 创建具体的 TypeHandler
 * @MappedTypes(StatusEnum.class)
 * public class StatusEnumHandler extends AbstractStringEnumTypeHandler<StatusEnum> {
 *     public StatusEnumHandler() {
 *         super(StatusEnum.class);
 *     }
 * }
 *
 * // 3. 在实体类或全局配置中注册
 * // 方式一：实体字段级别
 * public class UserPo extends BasePo {
 *     @TableField(typeHandler = StatusEnumHandler.class)
 *     private StatusEnum status;
 * }
 * // 方式二：mybatis-plus-config.yml 全局配置
 * // mybatis-plus.configuration.default-enum-type-handler: com.xxx.StatusEnumHandler
 * }</pre>
 *
 * @param <E> 枚举类型，必须实现 {@link BaseStringEnum} 接口
 * @see BaseStringEnum
 * @see AbstractByteEnumTypeHandler
 */
public abstract class AbstractStringEnumTypeHandler<E extends BaseStringEnum> extends BaseTypeHandler<E> {

    /** 枚举类的 Class 对象，用于获取所有枚举常量进行值匹配 */
    private final Class<E> enumClass;

    /**
     * 构造方法。
     *
     * @param enumClass 枚举类的 Class 对象，如 {@code StatusEnum.class}
     */
    protected AbstractStringEnumTypeHandler(Class<E> enumClass) {
        this.enumClass = enumClass;
    }

    /**
     * 将非空枚举参数设置到 PreparedStatement 中。
     * <p>
     * MyBatis 在执行 INSERT/UPDATE 时调用此方法，将 Java 枚举对象转换为数据库可存储的字符串。
     * </p>
     *
     * @param ps        PreparedStatement 实例
     * @param i         参数索引（从 1 开始）
     * @param parameter 枚举参数值，已保证非 null
     * @param jdbcType  JDBC 类型（通常为 VARCHAR）
     * @throws SQLException 如果数据库访问异常
     */
    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, E parameter, JdbcType jdbcType) throws SQLException {
        String v = parameter.getValue();
        if (v == null) {
            // 枚举的 value 为 null 时，写入数据库 NULL
            ps.setObject(i, null);
        } else {
            ps.setString(i, v);
        }
    }

    /**
     * 从 ResultSet 按列名读取字符串值，转换为对应的枚举常量。
     *
     * @param rs         ResultSet 实例
     * @param columnName 数据库列名
     * @return 匹配的枚举常量，无匹配时返回 null
     * @throws SQLException 如果数据库访问异常
     */
    @Override
    public E getNullableResult(ResultSet rs, String columnName) throws SQLException {
        String value = rs.getString(columnName);
        return matchEnum(value);
    }

    /**
     * 从 ResultSet 按列索引读取字符串值，转换为对应的枚举常量。
     *
     * @param rs          ResultSet 实例
     * @param columnIndex 列索引（从 1 开始）
     * @return 匹配的枚举常量，无匹配时返回 null
     * @throws SQLException 如果数据库访问异常
     */
    @Override
    public E getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        String value = rs.getString(columnIndex);
        return matchEnum(value);
    }

    /**
     * 从 CallableStatement（存储过程）按列索引读取字符串值，转换为对应的枚举常量。
     *
     * @param cs          CallableStatement 实例
     * @param columnIndex 列索引（从 1 开始）
     * @return 匹配的枚举常量，无匹配时返回 null
     * @throws SQLException 如果数据库访问异常
     */
    @Override
    public E getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        String value = cs.getString(columnIndex);
        return matchEnum(value);
    }

    /**
     * 根据字符串值匹配枚举常量。
     * <p>
     * 遍历枚举类的所有常量，通过 {@link BaseStringEnum#getValue()} 进行精确匹配。
     * 匹配逻辑使用 {@link Objects#equals}，对 null 值安全。
     * </p>
     *
     * @param value 数据库中的字符串值
     * @return 匹配的枚举常量，无匹配或 value 为 null 时返回 null
     */
    private E matchEnum(String value) {
        return Arrays.stream(this.enumClass.getEnumConstants())
                .filter(e -> Objects.equals(e.getValue(), value))
                .findFirst()
                .orElse(null);
    }
}