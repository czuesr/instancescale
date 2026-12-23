package com.instancescale.generatecode.model;

import lombok.Data;

import java.util.List;

/**
 * 数据库表信息模型。
 * <p>
 * 封装从数据库元数据中读取的单张表的完整信息，
 * 包括表名、注释、Java 类名、字段列表和主键信息。
 * 作为代码生成过程中的核心数据载体在各组件间传递。
 * </p>
 *
 * @author InstanceScale
 */
@Data
public class TableInfo {

    /** 数据库原始表名，例如 "sys_user" */
    private String tableName;

    /** 表注释/描述，来自数据库的 REMARKS 字段 */
    private String tableComment;

    /** 转换后的 Java 类名（大驼峰），例如 "SysUser" */
    private String className;

    /** 转换后的 Java 变量名（小驼峰），例如 "sysUser" */
    private String variableName;

    /** 表中所有列的信息列表 */
    private List<ColumnInfo> columns;

    /** 主键列信息，单主键时为对应的 ColumnInfo，无主键或多主键时为 null */
    private ColumnInfo primaryKey;
}
