package com.instancescale.generatecode.config;

import com.instancescale.generatecode.generator.CodeGenerator;
import com.instancescale.generatecode.generator.DefaultCodeGenerator;
import com.instancescale.generatecode.reader.JdbcTableReader;
import com.instancescale.generatecode.reader.TableReader;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import javax.sql.DataSource;

/**
 * 代码生成器自动配置类。
 * <p>
 * 仅在 {@code instancescale.generator.enabled=true} 时激活，
 * 注册 {@link TableReader} 和 {@link CodeGenerator} 两个核心 Bean。
 * </p>
 *
 * @author InstanceScale
 */
@AutoConfiguration
@ConditionalOnProperty(name = "instancescale.generator.enabled", havingValue = "true")
@EnableConfigurationProperties(GeneratorProperties.class)
public class GeneratorAutoConfiguration {

    /**
     * 创建基于 JDBC 的表元数据读取器。
     *
     * @param dataSource Spring 管理的数据源，用于获取数据库连接和元数据
     * @return {@link JdbcTableReader} 实例
     */
    @Bean
    public TableReader tableReader(DataSource dataSource) {
        return new JdbcTableReader(dataSource);
    }

    /**
     * 创建默认代码生成器。
     *
     * @param tableReader 表元数据读取器，负责从数据库读取表结构信息
     * @param properties  代码生成器配置属性
     * @return {@link DefaultCodeGenerator} 实例
     */
    @Bean
    public CodeGenerator codeGenerator(TableReader tableReader, GeneratorProperties properties) {
        return new DefaultCodeGenerator(tableReader, properties);
    }
}
