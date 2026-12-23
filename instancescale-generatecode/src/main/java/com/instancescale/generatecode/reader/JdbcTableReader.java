package com.instancescale.generatecode.reader;

import com.instancescale.generatecode.model.ColumnInfo;
import com.instancescale.generatecode.model.TableInfo;
import com.instancescale.generatecode.util.NameConverter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 基于 JDBC 的表元数据读取器实现。
 * <p>
 * 通过 {@link javax.sql.DataSource} 获取数据库连接，
 * 利用 {@link java.sql.DatabaseMetaData} 读取表名、列信息、主键等元数据，
 * 并将 JDBC 类型映射为 Java 类型。
 * 支持 MySQL 和 PostgreSQL 两种数据库的类型映射。
 * </p>
 *
 * @author InstanceScale
 */
@Slf4j
@RequiredArgsConstructor
public class JdbcTableReader implements TableReader {

    /** Spring 管理的数据源 */
    private final DataSource dataSource;

    /**
     * 读取指定表的元数据信息。
     * <p>
     * 流程：
     * 1. 获取数据库连接，读取 catalog 和 schema
     * 2. 一次性读取所有表的主键信息
     * 3. 遍历所有表，按表名列表过滤，读取每张表的列信息
     * 4. 转换为 {@link TableInfo} 对象列表
     * </p>
     *
     * @param tableNames  需要读取的表名列表，为 null 或空时读取所有表
     * @param tablePrefix 表名前缀，用于去除前缀后转换 Java 类名
     * @return 表信息列表
     * @throws IllegalStateException 当数据库元数据读取失败时抛出
     */
    public List<TableInfo> readTables(List<String> tableNames, String tablePrefix) {
        List<TableInfo> tables = new ArrayList<>();
        String catalog = null;
        String schema = null;

        try (Connection conn = dataSource.getConnection()) {
            catalog = conn.getCatalog();
            schema = conn.getSchema();
            DatabaseMetaData metaData = conn.getMetaData();

            Set<String> primaryKeys = readPrimaryKeys(metaData, catalog, schema, tableNames);

            try (ResultSet rs = metaData.getTables(catalog, schema, "%", new String[]{"TABLE"})) {
                while (rs.next()) {
                    String tableName = rs.getString("TABLE_NAME");
                    String tableComment = rs.getString("REMARKS");

                    if (tableNames != null && !tableNames.isEmpty() && !tableNames.contains(tableName)) {
                        continue;
                    }

                    TableInfo table = new TableInfo();
                    table.setTableName(tableName);
                    table.setTableComment(tableComment != null ? tableComment : tableName);
                    table.setClassName(NameConverter.toClassName(tableName, tablePrefix));
                    table.setVariableName(NameConverter.toVariableName(tableName, tablePrefix));
                    table.setColumns(readColumns(metaData, catalog, schema, tableName, primaryKeys));
                    table.setPrimaryKey(findPrimaryKey(table.getColumns()));
                    tables.add(table);
                    log.info("Read table: {} ({} columns)", tableName, table.getColumns().size());
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to read database metadata", e);
        }
        return tables;
    }

    /**
     * 读取所有表的主键列信息。
     *
     * @param metaData   数据库元数据
     * @param catalog    数据库 catalog
     * @param schema     数据库 schema
     * @param tableNames 需要读取的表名列表
     * @return 主键集合，格式为 "tableName.columnName"
     * @throws SQLException 当数据库查询失败时抛出
     */
    private Set<String> readPrimaryKeys(DatabaseMetaData metaData, String catalog, String schema, List<String> tableNames) throws SQLException {
        Set<String> pkSet = new HashSet<>();
        try (ResultSet rs = metaData.getPrimaryKeys(catalog, schema, "%")) {
            while (rs.next()) {
                String tableName = rs.getString("TABLE_NAME");
                String columnName = rs.getString("COLUMN_NAME");
                pkSet.add(tableName + "." + columnName);
            }
        }
        return pkSet;
    }

    /**
     * 读取指定表的所有列信息。
     *
     * @param metaData   数据库元数据
     * @param catalog    数据库 catalog
     * @param schema     数据库 schema
     * @param tableName  表名
     * @param primaryKeys 主键集合，用于判断列是否为主键
     * @return 列信息列表
     * @throws SQLException 当数据库查询失败时抛出
     */
    private List<ColumnInfo> readColumns(DatabaseMetaData metaData, String catalog, String schema,
                                          String tableName, Set<String> primaryKeys) throws SQLException {
        List<ColumnInfo> columns = new ArrayList<>();
        try (ResultSet rs = metaData.getColumns(catalog, schema, tableName, "%")) {
            while (rs.next()) {
                ColumnInfo column = new ColumnInfo();
                String colName = rs.getString("COLUMN_NAME");
                column.setColumnName(colName);
                column.setColumnComment(rs.getString("REMARKS"));
                column.setJdbcType(rs.getString("TYPE_NAME"));
                column.setNullable(rs.getInt("NULLABLE") == DatabaseMetaData.columnNullable);
                column.setDefaultValue(rs.getString("COLUMN_DEF"));
                column.setLength(rs.getInt("COLUMN_SIZE"));
                column.setDecimalDigits(rs.getInt("DECIMAL_DIGITS"));
                column.setAutoIncrement("YES".equals(rs.getString("IS_AUTOINCREMENT")));
                column.setPrimaryKey(primaryKeys.contains(tableName + "." + colName));
                column.setJavaFieldName(NameConverter.toFieldName(colName));
                String capName = NameConverter.toFieldName(colName);
                column.setCapFieldName(capName.isEmpty() ? "" : Character.toUpperCase(capName.charAt(0)) + capName.substring(1));
                column.setJavaType(mapToJavaType(column.getJdbcType()));
                columns.add(column);
            }
        }
        return columns;
    }

    /**
     * 从列信息列表中查找主键列。
     *
     * @param columns 列信息列表
     * @return 主键列信息，未找到时返回 null
     */
    private ColumnInfo findPrimaryKey(List<ColumnInfo> columns) {
        return columns.stream().filter(ColumnInfo::isPrimaryKey).findFirst().orElse(null);
    }

    /**
     * 将 JDBC 类型名称映射为 Java 类型名称。
     * <p>
     * 支持 MySQL 和 PostgreSQL 的常见类型，未识别的类型默认返回 String。
     * </p>
     *
     * @param jdbcType JDBC 类型名称，例如 "VARCHAR"、"INT8"
     * @return 对应的 Java 类型名称，例如 "String"、"Long"
     */
    private String mapToJavaType(String jdbcType) {
        if (jdbcType == null) return "String";
        switch (jdbcType.toUpperCase()) {
            // MySQL
            case "INT":
            case "INTEGER":
            // PostgreSQL
            case "INT4":
            case "SERIAL":
            case "SERIAL4":
                return "Integer";
            // MySQL
            case "TINYINT":
            // PostgreSQL
            case "SMALLINT":
            case "INT2":
            case "SMALLSERIAL":
                return "Byte";
            // MySQL
            case "BIGINT":
            // PostgreSQL
            case "INT8":
            case "BIGSERIAL":
            case "SERIAL8":
            case "OID":
                return "Long";
            case "VARCHAR":
            case "CHAR":
            // MySQL
            case "TEXT":
            case "LONGTEXT":
            case "MEDIUMTEXT":
            case "TINYTEXT":
            // PostgreSQL
            case "JSON":
            case "JSONB":
            case "UUID":
            case "XML":
                return "String";
            case "DECIMAL":
            case "NUMERIC":
            // MySQL
            case "DOUBLE":
            case "FLOAT":
            // PostgreSQL
            case "FLOAT8":
            case "DOUBLE PRECISION":
                return "BigDecimal";
            case "FLOAT4":
            case "REAL":
                return "Float";
            case "DATE":
                return "LocalDate";
            // MySQL
            case "DATETIME":
            case "TIMESTAMP":
            // PostgreSQL
            case "TIMESTAMPTZ":
            case "TIMESTAMP WITHOUT TIME ZONE":
            case "TIMESTAMP WITH TIME ZONE":
                return "LocalDateTime";
            // PostgreSQL
            case "TIME":
            case "TIMETZ":
            case "TIME WITHOUT TIME ZONE":
            case "TIME WITH TIME ZONE":
                return "LocalTime";
            case "BOOLEAN":
            case "BOOL":
            // MySQL
            case "BIT":
                return "Boolean";
            // MySQL
            case "BLOB":
            case "LONGBLOB":
            case "MEDIUMBLOB":
            // PostgreSQL
            case "BYTEA":
                return "byte[]";
            default:
                return "String";
        }
    }
}
