package com.instancescale.generatecode.model;

import lombok.Data;

/**
 * 数据库列信息模型。
 * <p>
 * 封装从数据库元数据中读取的单个列的完整信息，
 * 包括列名、注释、JDBC 类型、Java 类型、主键标记等。
 * 在代码生成过程中用于生成 PO 字段、DTO 字段和 Mapper XML 映射。
 * </p>
 *
 * @author InstanceScale
 */
@Data
public class ColumnInfo {

    /** 数据库原始列名，例如 "user_name" */
    private String columnName;

    /** 列注释/描述，来自数据库的 REMARKS 字段 */
    private String columnComment;

    /** 转换后的 Java 字段名（小驼峰），例如 "userName" */
    private String javaFieldName;

    /** 转换后的 Java 字段名首字母大写版本，用于生成 getter/setter 方法名，例如 "UserName" */
    private String capFieldName;

    /** 映射后的 Java 类型名称，例如 "String"、"Long"、"LocalDateTime" */
    private String javaType;

    /** 数据库原始 JDBC 类型名称，例如 "VARCHAR"、"INT8"、"TIMESTAMP" */
    private String jdbcType;

    /** 是否为主键列 */
    private boolean primaryKey;

    /** 是否允许为 null（对应 DatabaseMetaData.columnNullable） */
    private boolean nullable;

    /** 是否为自增列 */
    private boolean autoIncrement;

    /** 列的默认值（字符串形式），无默认值时为 null */
    private String defaultValue;

    /** 列的最大长度/精度（对应 COLUMN_SIZE） */
    private int length;

    /** 小数位数（对应 DECIMAL_DIGITS），整数类型时为 0 */
    private int decimalDigits;
}
