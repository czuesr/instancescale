package com.instancescale.model.handler;

import com.instancescale.model.inter.BaseByteEnum;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Objects;

/**
 * Byte 类型枚举的 MyBatis TypeHandler 抽象基类。
 * <p>
 * 实现了 {@link BaseByteEnum} 接口的枚举值与数据库 TINYINT/TINYINT UNSIGNED 类型字段之间的双向转换：
 * <ul>
 *   <li><b>Java → 数据库</b>：将枚举对象转换为其对应的 Byte 值（{@code getValue()}）写入数据库</li>
 *   <li><b>数据库 → Java</b>：从数据库读取 Byte 值，匹配对应的枚举常量返回</li>
 * </ul>
 * </p>
 *
 * <h3>适用场景：</h3>
 * <p>
 * 当枚举值用 Byte 表示时（如状态码：0=禁用, 1=启用, 2=待审核），
 * 使用此处理器可在数据库的 TINYINT 字段和 Java 枚举之间自动转换，
 * 避免手动在业务代码中做 {@code enum.getValue()} / {@code Enum.valueOf()} 转换。
 * </p>
 *
 * <h3>使用方式：</h3>
 * <pre>{@code
 * // 1. 定义实现 BaseByteEnum 接口的枚举
 * public enum UserStatus implements BaseByteEnum {
 *     DISABLED((byte) 0, "禁用"),
 *     ENABLED((byte) 1, "启用"),
 *     PENDING((byte) 2, "待审核");
 *
 *     private final Byte value;
 *     private final String label;
 *     // ... 构造方法和 getValue() 实现
 * }
 *
 * // 2. 创建具体的 TypeHandler
 * @MappedTypes(UserStatus.class)
 * public class UserStatusHandler extends AbstractByteEnumTypeHandler<UserStatus> {
 *     public UserStatusHandler() {
 *         super(UserStatus.class);
 *     }
 * }
 *
 * // 3. 在实体类中使用
 * public class UserPo extends BasePo {
 *     @TableField(typeHandler = UserStatusHandler.class)
 *     private UserStatus status;
 * }
 * }</pre>
 *
 * @param <E> 枚举类型，必须实现 {@link BaseByteEnum} 接口
 * @see BaseByteEnum
 * @see AbstractStringEnumTypeHandler
 */
public abstract class AbstractByteEnumTypeHandler<E extends BaseByteEnum> extends BaseTypeHandler<E> {

    /** 枚举类的 Class 对象，用于获取所有枚举常量进行值匹配 */
    private final Class<E> enumClass;

    /**
     * 构造方法。
     *
     * @param enumClass 枚举类的 Class 对象，如 {@code UserStatus.class}
     */
    protected AbstractByteEnumTypeHandler(Class<E> enumClass) {
        this.enumClass = enumClass;
    }

    /**
     * 将非空枚举参数设置到 PreparedStatement 中。
     * <p>
     * MyBatis 在执行 INSERT/UPDATE 时调用此方法，将 Java 枚举对象转换为数据库可存储的 Byte 值。
     * </p>
     *
     * @param ps        PreparedStatement 实例
     * @param i         参数索引（从 1 开始）
     * @param parameter 枚举参数值，已保证非 null
     * @param jdbcType  JDBC 类型（通常为 TINYINT）
     * @throws SQLException 如果数据库访问异常
     * @throws RuntimeException 如果枚举的 getValue() 返回 null
     */
    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, E parameter, JdbcType jdbcType) throws SQLException {
        try {
            Byte v = parameter.getValue();
            if (v == null) {
                // 枚举的 value 为 null 时，写入数据库 NULL
                ps.setObject(i, null);
            } else {
                // Byte 转基本类型 byte 写入，避免包装类 null 问题
                ps.setByte(i, v);
            }
        } catch (Exception e) {
            // getValue() 可能抛出异常（如枚举定义错误），包装为 RuntimeException 向上抛出
            throw new RuntimeException(e);
        }
    }

    /**
     * 从 ResultSet 按列名读取 Byte 值，转换为对应的枚举常量。
     * <p>
     * 注意：如果数据库列值为 SQL NULL，{@code rs.getByte()} 返回 0（而非 null），
     * 但 0 可能匹配到某个枚举常量。如果需要严格区分 null，应在业务层处理。
     * </p>
     *
     * @param rs         ResultSet 实例
     * @param columnName 数据库列名
     * @return 匹配的枚举常量，无匹配时返回 null
     * @throws SQLException 如果数据库访问异常
     */
    @Override
    public E getNullableResult(ResultSet rs, String columnName) throws SQLException {
        byte value = rs.getByte(columnName);
        return matchEnum(value);
    }

    /**
     * 从 ResultSet 按列索引读取 Byte 值，转换为对应的枚举常量。
     *
     * @param rs          ResultSet 实例
     * @param columnIndex 列索引（从 1 开始）
     * @return 匹配的枚举常量，无匹配时返回 null
     * @throws SQLException 如果数据库访问异常
     */
    @Override
    public E getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        byte value = rs.getByte(columnIndex);
        return matchEnum(value);
    }

    /**
     * 从 CallableStatement（存储过程）按列索引读取 Byte 值，转换为对应的枚举常量。
     *
     * @param cs          CallableStatement 实例
     * @param columnIndex 列索引（从 1 开始）
     * @return 匹配的枚举常量，无匹配时返回 null
     * @throws SQLException 如果数据库访问异常
     */
    @Override
    public E getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        byte value = cs.getByte(columnIndex);
        return matchEnum(value);
    }

    /**
     * 根据 Byte 值匹配枚举常量。
     * <p>
     * 遍历枚举类的所有常量，通过 {@link BaseByteEnum#getValue()} 进行精确匹配。
     * 使用 {@link Objects#equals} 进行比较，对包装类 null 值安全。
     * </p>
     *
     * @param value 数据库中的 Byte 值
     * @return 匹配的枚举常量，无匹配时返回 null
     */
    private E matchEnum(byte value) {
        return Arrays.stream(this.enumClass.getEnumConstants())
                .filter(e -> Objects.equals(e.getValue(), value))
                .findFirst()
                .orElse(null);
    }
}