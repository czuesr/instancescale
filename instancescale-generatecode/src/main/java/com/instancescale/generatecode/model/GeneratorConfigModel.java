package com.instancescale.generatecode.model;

import lombok.Data;

import java.util.List;

/**
 * 代码生成配置模型。
 * <p>
 * 封装代码生成器运行所需的所有配置参数，
 * 包括数据源信息、表名列表、包名结构、输出控制开关等。
 * 通常从 {@link com.instancescale.generatecode.config.GeneratorProperties} 构建而来。
 * </p>
 *
 * @author InstanceScale
 */
@Data
public class GeneratorConfigModel {

    /** 数据库连接 URL */
    private String url;

    /** 数据库用户名 */
    private String username;

    /** 数据库密码 */
    private String password;

    /** JDBC 驱动类名，默认 MySQL 驱动 */
    private String driverClassName = "com.mysql.cj.jdbc.Driver";

    /** 需要生成代码的表名列表，为空时生成所有表 */
    private List<String> tableNames;

    /** 表名前缀，生成类名时会去除此前缀，例如 "sys_" */
    private String tablePrefix = "";

    /** 基础包名，例如 "com.instancescale" */
    private String basePackage;

    /** 模块名称，用于生成注释中的模块标识 */
    private String moduleName = "";

    /** 作者名称，用于生成文件头部的 @author 注释 */
    private String author = "instancescale";

    /** 代码输出根目录，默认 "./generated-code" */
    private String outputDir = "./generated-code";

    /** 是否生成 PO（持久化对象）类 */
    private boolean generatePo = true;

    /** 是否生成 Mapper 接口 */
    private boolean generateMapper = true;

    /** 是否生成 Service 层（PO Service + Domain Service） */
    private boolean generateService = true;

    /** 是否生成 Controller 层 */
    private boolean generateController = true;

    /** 是否生成 MyBatis XML 映射文件 */
    private boolean generateXml = true;

    /** 是否生成 Swagger/OpenAPI 注解 */
    private boolean generateSwagger = true;

    /** 是否生成 API 接口定义（Feign/Service 接口） */
    private boolean generateApi = true;

    /** 是否生成业务 Service 实现类 */
    private boolean generateBizService = true;

    /** PO 类后缀，例如 "Po"，生成的类名为 "{表名}Po" */
    private String poSuffix = "Po";

    /** 基础设施模块名，PO/Mapper/Service 生成到该模块下 */
    private String infraModuleName = "instancescale-infrastructure";

    /** API 服务器模块名，Controller 生成到该模块下 */
    private String apiModuleName = "instancescale-apiserver";

    /** 业务服务模块名，Service 实现类生成到该模块下 */
    private String bizModuleName = "instancescale-bizservice";

    /** API 定义模块名，DTO/接口定义生成到该模块下 */
    private String apiApiModuleName = "instancescale-api";
}
