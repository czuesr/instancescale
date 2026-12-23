package com.instancescale.generatecode;

import com.instancescale.generatecode.config.GeneratorProperties;
import com.instancescale.generatecode.generator.DefaultCodeGenerator;
import com.instancescale.generatecode.reader.JdbcTableReader;
import com.zaxxer.hikari.HikariDataSource;

import javax.sql.DataSource;
import java.util.Collections;

public class PostgresGeneratorMain {

    public static void main(String[] args) {
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setJdbcUrl("jdbc:postgresql://localhost:5432/instancescale?remarksReporting=true");
        dataSource.setUsername("postgres");
        dataSource.setPassword(System.getenv().getOrDefault("DB_PASSWORD", "instancescale"));
        dataSource.setDriverClassName("org.postgresql.Driver");

        try {
            JdbcTableReader tableReader = new JdbcTableReader(dataSource);

            GeneratorProperties props = new GeneratorProperties();
            props.setBasePackage("com.instancescale.template");
            props.setModuleName("");
            props.setAuthor("instancescale");
            props.setTables(Collections.emptyList());
            props.setTablePrefix("");

            GeneratorProperties.Output output = new GeneratorProperties.Output();
            output.setDir("./generated-pg-code");
            output.setPo(true);
            output.setMapper(true);
            output.setService(true);
            output.setController(true);
            output.setXml(true);
            output.setSwagger(true);
            props.setOutput(output);
            props.setInfraModuleName("instancescale-infrastructure");
            props.setApiModuleName("instancescale-apiserver");
            props.setBizModuleName("instancescale-bizservice");
            props.setApiApiModuleName("instancescale-api");

            DefaultCodeGenerator generator = new DefaultCodeGenerator(tableReader, props);
            generator.generateAll();

            System.out.println("=== Code generated to ./generated-pg-code ===");
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            dataSource.close();
        }
    }
}
