package com.instancescale.generatecode.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * 代码生成器配置属性类。
 * <p>
 * 绑定 application.yml 中 {@code instancescale.generator.*} 前缀的配置项，
 * 提供数据源、输出控制、表名列表等配置。
 * </p>
 * <p>
 * 配置示例：
 * <pre>
 * instancescale:
 *   generator:
 *     enabled: true
 *     tables: [sys_user, sys_role]
 *     table-prefix: sys_
 *     base-package: com.instancescale
 * </pre>
 * </p>
 *
 * @author InstanceScale
 */
@Data
@ConfigurationProperties(prefix = "instancescale.generator")
public class GeneratorProperties {

    /** 是否启用代码生成器，false 时不注册相关 Bean */
    private boolean enabled = false;

    /** 数据源配置 */
    private Datasource datasource = new Datasource();

    /** 输出配置 */
    private Output output = new Output();

    /** 需要生成代码的表名列表，为空时生成数据库中所有表 */
    private List<String> tables;

    /** 表名前缀，生成类名时自动去除，例如 "sys_" */
    private String tablePrefix = "";

    /** 基础包名，生成代码的根包路径 */
    private String basePackage = "com.instancescale";

    /** 模块名称，用于代码注释标识 */
    private String moduleName = "";

    /** 作者名称，用于生成文件头部的 @author 注释 */
    private String author = "instancescale";

    /** PO 类后缀，生成的持久化对象类名会加上此后缀 */
    private String poSuffix = "Po";

    /** 基础设施模块名称，PO/Mapper/Service 生成到该模块 */
    private String infraModuleName = "instancescale-infrastructure";

    /** API 服务器模块名称，Controller 生成到该模块 */
    private String apiModuleName = "instancescale-apiserver";

    /** 业务服务模块名称，Service 实现类生成到该模块 */
    private String bizModuleName = "instancescale-bizservice";

    /** API 定义模块名称，DTO/接口定义生成到该模块 */
    private String apiApiModuleName = "instancescale-api";

    /**
     * 数据源配置内部类。
     * <p>
     * 包含 JDBC 连接所需的基本参数：URL、用户名、密码和驱动类名。
     * </p>
     */
    @Data
    public static class Datasource {

        /** 数据库连接 URL */
        private String url;

        /** 数据库用户名 */
        private String username;

        /** 数据库密码 */
        private String password;

        /** JDBC 驱动类名，默认为 MySQL 驱动 */
        private String driverClassName = "com.mysql.cj.jdbc.Driver";
    }

    /**
     * 输出配置内部类。
     * <p>
     * 控制代码生成的输出目录和各层代码的生成开关。
     * </p>
     */
    @Data
    public static class Output {

        /** 代码输出根目录 */
        private String dir = "./generated-code";

        /** 是否生成 PO（持久化对象） */
        private boolean po = true;

        /** 是否生成 Mapper 接口 */
        private boolean mapper = true;

        /** 是否生成 Service 层 */
        private boolean service = true;

        /** 是否生成 Controller 层 */
        private boolean controller = true;

        /** 是否生成 MyBatis XML 映射文件 */
        private boolean xml = true;

        /** 是否生成 Swagger/OpenAPI 注解 */
        private boolean swagger = true;
    }
}
