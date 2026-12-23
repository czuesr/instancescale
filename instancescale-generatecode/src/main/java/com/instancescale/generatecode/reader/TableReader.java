package com.instancescale.generatecode.reader;

import com.instancescale.generatecode.model.TableInfo;

import java.util.List;

/**
 * 数据库表元数据读取器接口。
 * <p>
 * 定义从数据库读取表结构信息的能力，
 * 返回的 {@link TableInfo} 列表将作为代码生成的数据源。
 * </p>
 *
 * @author InstanceScale
 */
public interface TableReader {

    /**
     * 读取指定表的元数据信息。
     *
     * @param tableNames 需要读取的表名列表，为 null 或空时读取所有表
     * @param tablePrefix 表名前缀，用于过滤和转换类名
     * @return 表信息列表，包含列信息、主键等元数据
     */
    List<TableInfo> readTables(List<String> tableNames, String tablePrefix);
}
