package com.instancescale.generatecode.generator;

import com.instancescale.generatecode.config.GeneratorProperties;
import com.instancescale.generatecode.model.ColumnInfo;
import com.instancescale.generatecode.model.GeneratorConfigModel;
import com.instancescale.generatecode.model.TableInfo;
import com.instancescale.generatecode.reader.TableReader;
import com.instancescale.generatecode.template.SimpleTemplateRenderer;
import com.instancescale.generatecode.template.TemplateRenderer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 默认代码生成器实现。
 * <p>
 * 基于模板引擎生成完整的分层代码，包括：
 * <ul>
 *   <li>DTO（请求/响应数据传输对象）</li>
 *   <li>API 接口定义（Feign/Service 接口）</li>
 *   <li>PO（持久化对象）</li>
 *   <li>Mapper 接口和 XML 映射文件</li>
 *   <li>Service 层（PO Service + Domain Service）</li>
 *   <li>Service 实现类</li>
 *   <li>Controller 层</li>
 * </ul>
 * 支持 Api/Admin 两套接口的代码生成。
 * </p>
 *
 * @author InstanceScale
 */
@Slf4j
@RequiredArgsConstructor
public class DefaultCodeGenerator implements CodeGenerator {

    /** 表元数据读取器 */
    private final TableReader tableReader;
    /** 代码生成器配置 */
    private final GeneratorProperties properties;
    /** 模板渲染器实例 */
    private final TemplateRenderer renderer = new SimpleTemplateRenderer();

    /**
     * 根据指定配置生成代码。
     *
     * @param config 代码生成配置，包含表名、包名等信息
     */
    @Override
    public void generate(GeneratorConfigModel config) {
        List<TableInfo> tables = tableReader.readTables(config.getTableNames(), config.getTablePrefix());
        generateFiles(tables, config);
    }

    /**
     * 根据全局配置生成所有代码。
     * <p>
     * 从 {@link GeneratorProperties} 构建配置模型，然后调用 {@link #generateFiles} 生成。
     * </p>
     */
    @Override
    public void generateAll() {
        GeneratorConfigModel config = buildConfig();
        List<TableInfo> tables = tableReader.readTables(properties.getTables(), properties.getTablePrefix());
        generateFiles(tables, config);
    }

    /**
     * 从全局配置属性构建代码生成配置模型。
     *
     * @return 填充好的 {@link GeneratorConfigModel} 实例
     */
    private GeneratorConfigModel buildConfig() {
        GeneratorConfigModel config = new GeneratorConfigModel();
        config.setTablePrefix(properties.getTablePrefix());
        config.setBasePackage(properties.getBasePackage());
        config.setModuleName(properties.getModuleName());
        config.setAuthor(properties.getAuthor());
        config.setOutputDir(properties.getOutput().getDir());
        config.setGeneratePo(properties.getOutput().isPo());
        config.setGenerateMapper(properties.getOutput().isMapper());
        config.setGenerateService(properties.getOutput().isService());
        config.setGenerateController(properties.getOutput().isController());
        config.setGenerateXml(properties.getOutput().isXml());
        config.setGenerateSwagger(properties.getOutput().isSwagger());
        config.setGenerateApi(properties.getOutput().isSwagger());
        config.setGenerateBizService(properties.getOutput().isService());
        config.setPoSuffix(properties.getPoSuffix());
        config.setInfraModuleName(properties.getInfraModuleName());
        config.setApiModuleName(properties.getApiModuleName());
        config.setBizModuleName(properties.getBizModuleName());
        config.setApiApiModuleName(properties.getApiApiModuleName());
        return config;
    }

    /**
     * 核心生成方法：遍历所有表，根据配置开关生成各层代码文件。
     * <p>
     * 生成顺序：DTO -> API 接口 -> PO -> Mapper -> Service -> ServiceImpl -> Controller -> XML
     * 最后生成 application.yml 配置文件。
     * </p>
     *
     * @param tables 需要生成代码的表信息列表
     * @param config 代码生成配置
     */
    private void generateFiles(List<TableInfo> tables, GeneratorConfigModel config) {
        createEmptyDirs(config);
        for (TableInfo table : tables) {
            log.info("Generating code for table: {}", table.getTableName());
            if (config.isGenerateApi()) {
                generateDtoReq(table, config, "Api");
                generateDtoRes(table, config, "Api");
                generateDtoReq(table, config, "Admin");
                generateDtoRes(table, config, "Admin");
                generateApiServiceInterface(table, config);
                generateAdminServiceInterface(table, config);
            }
            if (config.isGeneratePo()) {
                generatePo(table, config);
            }
            if (config.isGenerateMapper()) {
                generateMapper(table, config);
            }
            if (config.isGenerateService()) {
                generatePoService(table, config);
                generateDomainService(table, config);
            }
            if (config.isGenerateBizService()) {
                generateApiServiceImpl(table, config);
                generateAdminServiceImpl(table, config);
            }
            if (config.isGenerateController()) {
                generateApiController(table, config);
                generateAdminController(table, config);
            }
            if (config.isGenerateXml()) {
                generateXml(table, config);
            }
        }
        generateApplicationYml(config);
        log.info("Code generation completed for {} tables", tables.size());
    }

    /**
     * 预创建所有模块的目录结构。
     * <p>
     * 在生成代码前确保所有目标目录已存在，避免文件写入时因目录不存在而失败。
     * 包括 API 模块、API 服务器模块、业务服务模块和基础设施模块的子目录。
     * </p>
     *
     * @param config 代码生成配置
     */
    private void createEmptyDirs(GeneratorConfigModel config) {
        String basePkg = config.getBasePackage().replace('.', File.separatorChar);
        String baseDir = config.getOutputDir();

        String[] apiSubDirs = {
                "dto/req", "dto/res/api", "dto/res/admin",
                "api", "admin",
                "constants", "enums", "errorcode", "feign", "handler", "mq/constants"
        };
        for (String sub : apiSubDirs) {
            ensureDir(Paths.get(baseDir, config.getApiApiModuleName(), "src", "main", "java",
                    basePkg, sub));
        }

        String[] apiServerSubDirs = {
                "config", "rest/api", "rest/admin", "rest/feign"
        };
        for (String sub : apiServerSubDirs) {
            ensureDir(Paths.get(baseDir, config.getApiModuleName(), "src", "main", "java",
                    basePkg, sub));
        }

        String[] bizSubDirs = {
                "service/api/impl", "service/admin/impl",
                "service/domain", "service/external/feign", "service/logging"
        };
        for (String sub : bizSubDirs) {
            ensureDir(Paths.get(baseDir, config.getBizModuleName(), "src", "main", "java",
                    basePkg, sub));
        }

        String[] infraSubDirs = {
                "constants", "persistence/dao", "properties", "utils",
                "persistence/po", "persistence/mapper", "persistence/service", "persistence/domain"
        };
        for (String sub : infraSubDirs) {
            ensureDir(Paths.get(baseDir, config.getInfraModuleName(), "src", "main", "java",
                    basePkg, sub));
        }
        ensureDir(Paths.get(baseDir, config.getInfraModuleName(), "src", "main", "resources", "mapper"));
        ensureDir(Paths.get(baseDir, config.getApiModuleName(), "src", "main", "resources"));
    }

    /**
     * 确保指定目录存在，不存在则递归创建。
     *
     * @param dir 目标目录路径
     */
    private void ensureDir(Path dir) {
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            log.warn("Failed to create directory: {}", dir, e);
        }
    }

    /**
     * 生成请求 DTO 类（Api 和 Admin 两套）。
     *
     * @param table  表信息
     * @param config 代码生成配置
     * @param suffix 后缀，"Api" 或 "Admin"
     */
    private void generateDtoReq(TableInfo table, GeneratorConfigModel config, String suffix) {
        Map<String, Object> ctx = buildContext(table, config);
        String dtoPackage = config.getBasePackage() + ".dto.req";
        ctx.put("dtoPackage", dtoPackage);
        ctx.put("dtoClassName", table.getClassName() + suffix + "ReqDTO");
        ctx.put("dtoSuffix", suffix + "ReqDTO");
        ctx.put("hasBigDecimal", hasType(table, "BigDecimal"));
        ctx.put("hasLocalDate", hasType(table, "LocalDate"));
        ctx.put("hasLocalDateTime", hasType(table, "LocalDateTime"));
        ctx.put("hasLocalTime", hasType(table, "LocalTime"));
        ctx.put("hasList", false);
        String content = renderer.render(DTO_REQ_TEMPLATE, ctx);
        String fileName = table.getClassName() + suffix + "ReqDTO.java";
        writeFile(content, getModulePath(config.getApiApiModuleName(), config, dtoPackage, fileName));
    }

    /**
     * 生成响应 DTO 类（Api 和 Admin 两套）。
     *
     * @param table  表信息
     * @param config 代码生成配置
     * @param suffix 后缀，"Api" 或 "Admin"
     */
    private void generateDtoRes(TableInfo table, GeneratorConfigModel config, String suffix) {
        Map<String, Object> ctx = buildContext(table, config);
        String resPkg = suffix.equals("Admin") ? "dto.res.admin" : "dto.res.api";
        String dtoPackage = config.getBasePackage() + "." + resPkg;
        ctx.put("dtoPackage", dtoPackage);
        ctx.put("dtoClassName", table.getClassName() + suffix + "ResDTO");
        ctx.put("dtoSuffix", suffix + "ResDTO");
        ctx.put("hasBigDecimal", hasType(table, "BigDecimal"));
        ctx.put("hasLocalDate", hasType(table, "LocalDate"));
        ctx.put("hasLocalDateTime", hasType(table, "LocalDateTime"));
        ctx.put("hasLocalTime", hasType(table, "LocalTime"));
        ctx.put("hasList", true);
        String content = renderer.render(DTO_RES_TEMPLATE, ctx);
        String fileName = table.getClassName() + suffix + "ResDTO.java";
        writeFile(content, getModulePath(config.getApiApiModuleName(), config, dtoPackage, fileName));
    }

    /**
     * 生成 Api 服务接口定义（包含 CRUD 操作的 RESTful 接口声明）。
     *
     * @param table  表信息
     * @param config 代码生成配置
     */
    private void generateApiServiceInterface(TableInfo table, GeneratorConfigModel config) {
        Map<String, Object> ctx = buildContext(table, config);
        String apiServicePackage = config.getBasePackage() + ".api";
        ctx.put("servicePackage", apiServicePackage);
        ctx.put("dtoReqPackage", config.getBasePackage() + ".dto.req");
        ctx.put("dtoResPackage", config.getBasePackage() + ".dto.res.api");
        ctx.put("serviceClassName", table.getClassName() + "ApiService");
        ctx.put("reqDtoName", table.getClassName() + "ApiReqDTO");
        ctx.put("resDtoName", table.getClassName() + "ApiResDTO");
        ctx.put("suffix", "Api");
        ctx.put("mappingPrefix", "/" + table.getVariableName());
        String content = renderer.render(SERVICE_INTERFACE_TEMPLATE, ctx);
        String fileName = table.getClassName() + "ApiService.java";
        writeFile(content, getModulePath(config.getApiApiModuleName(), config, apiServicePackage, fileName));
    }

    /**
     * 生成 Admin 服务接口定义（管理后台的 CRUD 接口声明）。
     *
     * @param table  表信息
     * @param config 代码生成配置
     */
    private void generateAdminServiceInterface(TableInfo table, GeneratorConfigModel config) {
        Map<String, Object> ctx = buildContext(table, config);
        String adminServicePackage = config.getBasePackage() + ".admin";
        ctx.put("servicePackage", adminServicePackage);
        ctx.put("dtoReqPackage", config.getBasePackage() + ".dto.req");
        ctx.put("dtoResPackage", config.getBasePackage() + ".dto.res.admin");
        ctx.put("serviceClassName", table.getClassName() + "AdminService");
        ctx.put("reqDtoName", table.getClassName() + "AdminReqDTO");
        ctx.put("resDtoName", table.getClassName() + "AdminResDTO");
        ctx.put("suffix", "Admin");
        ctx.put("mappingPrefix", "/admin/" + table.getVariableName());
        String content = renderer.render(SERVICE_INTERFACE_TEMPLATE, ctx);
        String fileName = table.getClassName() + "AdminService.java";
        writeFile(content, getModulePath(config.getApiApiModuleName(), config, adminServicePackage, fileName));
    }

    /**
     * 生成 PO（持久化对象）类。
     *
     * @param table  表信息
     * @param config 代码生成配置
     */
    private void generatePo(TableInfo table, GeneratorConfigModel config) {
        Map<String, Object> ctx = buildContext(table, config);
        ctx.put("hasBigDecimal", hasType(table, "BigDecimal"));
        ctx.put("hasLocalDate", hasType(table, "LocalDate"));
        ctx.put("hasLocalDateTime", hasType(table, "LocalDateTime"));
        ctx.put("hasLocalTime", hasType(table, "LocalTime"));
        ctx.put("swagger", config.isGenerateSwagger());
        String content = renderer.render(PO_TEMPLATE, ctx);
        String poPackage = config.getBasePackage() + ".persistence.po";
        String fileName = table.getClassName() + config.getPoSuffix() + ".java";
        writeFile(content, getModulePath(config.getInfraModuleName(), config, poPackage, fileName));
    }

    /**
     * 生成 MyBatis-Plus Mapper 接口。
     *
     * @param table  表信息
     * @param config 代码生成配置
     */
    private void generateMapper(TableInfo table, GeneratorConfigModel config) {
        Map<String, Object> ctx = buildContext(table, config);
        String mapperPackage = config.getBasePackage() + ".persistence.mapper";
        ctx.put("mapperPackage", mapperPackage);
        String poPackage = config.getBasePackage() + ".persistence.po";
        ctx.put("poPackage", poPackage);
        String fileName = table.getClassName() + config.getPoSuffix() + "Mapper.java";
        String content = renderer.render(MAPPER_TEMPLATE, ctx);
        writeFile(content, getModulePath(config.getInfraModuleName(), config, mapperPackage, fileName));
    }

    /**
     * 生成 PO Service 类（MyBatis-Plus 的 ServiceImpl 封装）。
     *
     * @param table  表信息
     * @param config 代码生成配置
     */
    private void generatePoService(TableInfo table, GeneratorConfigModel config) {
        Map<String, Object> ctx = buildContext(table, config);
        String poPackage = config.getBasePackage() + ".persistence.po";
        String mapperPackage = config.getBasePackage() + ".persistence.mapper";
        String servicePackage = config.getBasePackage() + ".persistence.service";
        ctx.put("poPackage", poPackage);
        ctx.put("mapperPackage", mapperPackage);
        ctx.put("servicePackage", servicePackage);
        String fileName = table.getClassName() + config.getPoSuffix() + "Service.java";
        String content = renderer.render(PO_SERVICE_TEMPLATE, ctx);
        writeFile(content, getModulePath(config.getInfraModuleName(), config, servicePackage, fileName));
    }

    /**
     * 生成 Domain Service 类（领域服务，封装业务逻辑）。
     *
     * @param table  表信息
     * @param config 代码生成配置
     */
    private void generateDomainService(TableInfo table, GeneratorConfigModel config) {
        Map<String, Object> ctx = buildContext(table, config);
        String domainPackage = config.getBasePackage() + ".persistence.domain";
        ctx.put("domainServicePackage", domainPackage);
        String poPackage = config.getBasePackage() + ".persistence.po";
        ctx.put("poPackage", poPackage);
        String mapperPackage = config.getBasePackage() + ".persistence.mapper";
        ctx.put("mapperPackage", mapperPackage);
        String servicePackage = config.getBasePackage() + ".persistence.service";
        ctx.put("servicePackage", servicePackage);
        ctx.put("hasBigDecimal", hasType(table, "BigDecimal"));
        ctx.put("hasLocalDate", hasType(table, "LocalDate"));
        ctx.put("hasLocalDateTime", hasType(table, "LocalDateTime"));
        ctx.put("hasLocalTime", hasType(table, "LocalTime"));
        String content = renderer.render(DOMAIN_SERVICE_TEMPLATE, ctx);
        String fileName = table.getClassName() + "DomainService.java";
        writeFile(content, getModulePath(config.getInfraModuleName(), config, domainPackage, fileName));
    }

    /**
     * 生成 Api 服务实现类。
     *
     * @param table  表信息
     * @param config 代码生成配置
     */
    private void generateApiServiceImpl(TableInfo table, GeneratorConfigModel config) {
        Map<String, Object> ctx = buildContext(table, config);
        String implPackage = config.getBasePackage() + ".service.api.impl";
        ctx.put("implPackage", implPackage);
        ctx.put("servicePackage", config.getBasePackage() + ".api");
        ctx.put("domainServicePackage", config.getBasePackage() + ".persistence.domain");
        ctx.put("serviceClassName", table.getClassName() + "ApiService");
        ctx.put("implClassName", table.getClassName() + "ApiServiceImpl");
        ctx.put("reqDtoName", table.getClassName() + "ApiReqDTO");
        ctx.put("resDtoName", table.getClassName() + "ApiResDTO");
        ctx.put("dtoReqPackage", config.getBasePackage() + ".dto.req");
        ctx.put("dtoResPackage", config.getBasePackage() + ".dto.res.api");
        ctx.put("suffix", "Api");
        String content = renderer.render(SERVICE_IMPL_TEMPLATE, ctx);
        String fileName = table.getClassName() + "ApiServiceImpl.java";
        writeFile(content, getModulePath(config.getBizModuleName(), config, implPackage, fileName));
    }

    /**
     * 生成 Admin 服务实现类。
     *
     * @param table  表信息
     * @param config 代码生成配置
     */
    private void generateAdminServiceImpl(TableInfo table, GeneratorConfigModel config) {
        Map<String, Object> ctx = buildContext(table, config);
        String implPackage = config.getBasePackage() + ".service.admin.impl";
        ctx.put("implPackage", implPackage);
        ctx.put("servicePackage", config.getBasePackage() + ".admin");
        ctx.put("domainServicePackage", config.getBasePackage() + ".persistence.domain");
        ctx.put("serviceClassName", table.getClassName() + "AdminService");
        ctx.put("implClassName", table.getClassName() + "AdminServiceImpl");
        ctx.put("reqDtoName", table.getClassName() + "AdminReqDTO");
        ctx.put("resDtoName", table.getClassName() + "AdminResDTO");
        ctx.put("dtoReqPackage", config.getBasePackage() + ".dto.req");
        ctx.put("dtoResPackage", config.getBasePackage() + ".dto.res.admin");
        ctx.put("suffix", "Admin");
        String content = renderer.render(SERVICE_IMPL_TEMPLATE, ctx);
        String fileName = table.getClassName() + "AdminServiceImpl.java";
        writeFile(content, getModulePath(config.getBizModuleName(), config, implPackage, fileName));
    }

    /**
     * 生成 Api Controller 类（RESTful 接口控制器）。
     *
     * @param table  表信息
     * @param config 代码生成配置
     */
    private void generateApiController(TableInfo table, GeneratorConfigModel config) {
        Map<String, Object> ctx = buildContext(table, config);
        String controllerPackage = config.getBasePackage() + ".rest.api";
        ctx.put("controllerPackage", controllerPackage);
        ctx.put("servicePackage", config.getBasePackage() + ".api");
        ctx.put("dtoReqPackage", config.getBasePackage() + ".dto.req");
        ctx.put("dtoResPackage", config.getBasePackage() + ".dto.res.api");
        ctx.put("serviceClassName", table.getClassName() + "ApiService");
        ctx.put("reqDtoName", table.getClassName() + "ApiReqDTO");
        ctx.put("resDtoName", table.getClassName() + "ApiResDTO");
        ctx.put("mappingPrefix", "/" + table.getVariableName());
        ctx.put("controllerSuffix", "Api");
        String content = renderer.render(CONTROLLER_TEMPLATE, ctx);
        String fileName = table.getClassName() + "ApiController.java";
        writeFile(content, getModulePath(config.getApiModuleName(), config, controllerPackage, fileName));
    }

    /**
     * 生成 Admin Controller 类（管理后台接口控制器）。
     *
     * @param table  表信息
     * @param config 代码生成配置
     */
    private void generateAdminController(TableInfo table, GeneratorConfigModel config) {
        Map<String, Object> ctx = buildContext(table, config);
        String controllerPackage = config.getBasePackage() + ".rest.admin";
        ctx.put("controllerPackage", controllerPackage);
        ctx.put("servicePackage", config.getBasePackage() + ".admin");
        ctx.put("dtoReqPackage", config.getBasePackage() + ".dto.req");
        ctx.put("dtoResPackage", config.getBasePackage() + ".dto.res.admin");
        ctx.put("serviceClassName", table.getClassName() + "AdminService");
        ctx.put("reqDtoName", table.getClassName() + "AdminReqDTO");
        ctx.put("resDtoName", table.getClassName() + "AdminResDTO");
        ctx.put("mappingPrefix", "/admin/" + table.getVariableName());
        ctx.put("controllerSuffix", "Admin");
        String content = renderer.render(CONTROLLER_TEMPLATE, ctx);
        String fileName = table.getClassName() + "AdminController.java";
        writeFile(content, getModulePath(config.getApiModuleName(), config, controllerPackage, fileName));
    }

    /**
     * 生成 MyBatis XML 映射文件（包含 ResultMap 定义）。
     *
     * @param table  表信息
     * @param config 代码生成配置
     */
    private void generateXml(TableInfo table, GeneratorConfigModel config) {
        Map<String, Object> ctx = buildContext(table, config);
        String mapperPackage = config.getBasePackage() + ".persistence.mapper";
        ctx.put("mapperPackage", mapperPackage);
        String poPackage = config.getBasePackage() + ".persistence.po";
        ctx.put("poPackage", poPackage);
        String content = renderer.render(XML_TEMPLATE, ctx);
        String fileName = table.getClassName() + config.getPoSuffix() + "Mapper.xml";
        String baseDir = config.getOutputDir();
        writeFile(content, Paths.get(baseDir, config.getInfraModuleName(),
                "src", "main", "resources", "mapper", fileName).toString());
    }

    /**
     * 生成各模块的 application.yml 配置文件。
     *
     * @param config 代码生成配置
     */
    private void generateApplicationYml(GeneratorConfigModel config) {
        String content = renderer.render(APPLICATION_YML_TEMPLATE, new HashMap<>());
        String baseDir = config.getOutputDir();
        writeFile(content, Paths.get(baseDir, config.getApiModuleName(),
                "src", "main", "resources", "application.yml").toString());
        writeFile(content, Paths.get(baseDir, config.getBizModuleName(),
                "src", "main", "resources", "application.yml").toString());
        writeFile(content, Paths.get(baseDir, config.getInfraModuleName(),
                "src", "main", "resources", "application.yml").toString());
    }

    /**
     * 构建模板渲染上下文，填充表信息和配置信息到 Map 中。
     *
     * @param table  表信息
     * @param config 代码生成配置
     * @return 模板上下文 Map
     */
    private Map<String, Object> buildContext(TableInfo table, GeneratorConfigModel config) {
        Map<String, Object> ctx = new HashMap<>();
        String basePkg = config.getBasePackage();
        String poClassName = table.getClassName() + config.getPoSuffix();

        ctx.put("packageName", basePkg);
        ctx.put("moduleName", config.getModuleName());
        ctx.put("author", config.getAuthor());
        ctx.put("date", LocalDate.now().toString());
        ctx.put("tableName", table.getTableName());
        ctx.put("tableComment", table.getTableComment() != null ? table.getTableComment() : "");
        ctx.put("className", table.getClassName());
        ctx.put("poClassName", poClassName);
        ctx.put("mapperName", poClassName + "Mapper");
        ctx.put("serviceImplName", poClassName + "Service");
        ctx.put("variableName", table.getVariableName());
        ctx.put("columns", table.getColumns());
        ctx.put("pk", table.getPrimaryKey());
        ctx.put("pkType", getPkType(table));
        ctx.put("poPackage", basePkg + ".persistence.po");
        ctx.put("mapperPackage", basePkg + ".persistence.mapper");
        ctx.put("servicePackage", basePkg + ".persistence.service");
        ctx.put("mapperXmlPackage", basePkg + ".persistence.mapper");
        return ctx;
    }

    /**
     * 获取主键的 Java 类型名称。
     *
     * @param table 表信息
     * @return 主键类型名称，无主键时默认返回 "Long"
     */
    private String getPkType(TableInfo table) {
        ColumnInfo pk = table.getPrimaryKey();
        return pk != null ? pk.getJavaType() : "Long";
    }

    /**
     * 检查表中是否存在指定 Java 类型的列。
     *
     * @param table    表信息
     * @param javaType Java 类型名称，例如 "BigDecimal"
     * @return 如果存在该类型的列返回 true
     */
    private boolean hasType(TableInfo table, String javaType) {
        return table.getColumns().stream().anyMatch(c -> javaType.equals(c.getJavaType()));
    }

    /**
     * 拼接模块内的文件完整路径。
     *
     * @param moduleName  模块名称
     * @param config      代码生成配置
     * @param packageName Java 包名
     * @param fileName    文件名
     * @return 文件的完整路径字符串
     */
    private String getModulePath(String moduleName, GeneratorConfigModel config, String packageName, String fileName) {
        String baseDir = config.getOutputDir();
        String pkgPath = packageName.replace('.', File.separatorChar);
        return Paths.get(baseDir, moduleName, "src", "main", "java", pkgPath, fileName).toString();
    }

    /**
     * 将内容写入指定路径的文件。
     *
     * @param content  文件内容
     * @param filePath 文件完整路径
     */
    private void writeFile(String content, String filePath) {
        try {
            Path path = Paths.get(filePath);
            Files.createDirectories(path.getParent());
            Files.write(path, content.getBytes(StandardCharsets.UTF_8));
            log.info("Generated: {}", filePath);
        } catch (IOException e) {
            log.error("Failed to write file: {}", filePath, e);
        }
    }

    // ---- 以下为 Velocity 风格模板常量 ----

    /** 请求 DTO 模板：包含 Serializable 实现、Swagger 注解、字段定义 */
    private static final String DTO_REQ_TEMPLATE =
            "package ${dtoPackage};\n" +
            "\n" +
            "import io.swagger.v3.oas.annotations.media.Schema;\n" +
            "import lombok.Data;\n" +
            "\n" +
            "import java.io.Serializable;\n" +
            "#if(${hasBigDecimal})import java.math.BigDecimal;\n#end\n" +
            "#if(${hasLocalDate})import java.time.LocalDate;\n#end\n" +
            "#if(${hasLocalDateTime})import java.time.LocalDateTime;\n#end\n" +
            "#if(${hasLocalTime})import java.time.LocalTime;\n#end\n" +
            "\n" +
            "@Data\n" +
            "@Schema(description = \"${tableComment}\")\n" +
            "public class ${dtoClassName} implements Serializable {\n" +
            "\n" +
            "#foreach($col in ${columns})\n" +
            "#if(!${col.primaryKey} || !${col.autoIncrement})\n" +
            "    @Schema(description = \"${col.columnComment}\")\n" +
            "    private ${col.javaType} ${col.javaFieldName};\n" +
            "#end\n" +
            "#end\n" +
            "}\n";

    /** 响应 DTO 模板：包含所有列（含自增主键） */
    private static final String DTO_RES_TEMPLATE =
            "package ${dtoPackage};\n" +
            "\n" +
            "import io.swagger.v3.oas.annotations.media.Schema;\n" +
            "import lombok.Data;\n" +
            "\n" +
            "import java.io.Serializable;\n" +
            "#if(${hasBigDecimal})import java.math.BigDecimal;\n#end\n" +
            "#if(${hasLocalDate})import java.time.LocalDate;\n#end\n" +
            "#if(${hasLocalDateTime})import java.time.LocalDateTime;\n#end\n" +
            "#if(${hasLocalTime})import java.time.LocalTime;\n#end\n" +
            "\n" +
            "@Data\n" +
            "@Schema(description = \"${tableComment}\")\n" +
            "public class ${dtoClassName} implements Serializable {\n" +
            "\n" +
            "#foreach($col in ${columns})\n" +
            "    @Schema(description = \"${col.columnComment}\")\n" +
            "    private ${col.javaType} ${col.javaFieldName};\n" +
            "#end\n" +
            "}\n";

    /** 服务接口模板：包含 CRUD RESTful 接口声明 */
    private static final String SERVICE_INTERFACE_TEMPLATE =
            "package ${servicePackage};\n" +
            "\n" +
            "import ${dtoReqPackage}.${reqDtoName};\n" +
            "import ${dtoResPackage}.${resDtoName};\n" +
            "import com.instancescale.model.api.response.ApiResult;\n" +
            "import io.swagger.v3.oas.annotations.Operation;\n" +
            "import io.swagger.v3.oas.annotations.tags.Tag;\n" +
            "import jakarta.validation.Valid;\n" +
            "import org.springframework.web.bind.annotation.*;\n" +
            "import java.util.List;\n" +
            "\n" +
            "@Tag(name = \"${tableComment}\")\n" +
            "@RequestMapping(\"${mappingPrefix}\")\n" +
            "public interface ${serviceClassName} {\n" +
            "\n" +
            "    @Operation(summary = \"查询${tableComment}列表\")\n" +
            "    @GetMapping(\"/list\")\n" +
            "    ApiResult<List<${resDtoName}>> list(${reqDtoName} req);\n" +
            "\n" +
            "    @Operation(summary = \"根据ID查询${tableComment}\")\n" +
            "    @GetMapping(\"/{id}\")\n" +
            "    ApiResult<${resDtoName}> get(@PathVariable ${pkType} id);\n" +
            "\n" +
            "    @Operation(summary = \"新增${tableComment}\")\n" +
            "    @PostMapping\n" +
            "    ApiResult<Boolean> add(@Valid @RequestBody ${reqDtoName} req);\n" +
            "\n" +
            "    @Operation(summary = \"修改${tableComment}\")\n" +
            "    @PutMapping\n" +
            "    ApiResult<Boolean> update(@Valid @RequestBody ${reqDtoName} req);\n" +
            "\n" +
            "    @Operation(summary = \"删除${tableComment}\")\n" +
            "    @DeleteMapping(\"/{id}\")\n" +
            "    ApiResult<Boolean> delete(@PathVariable ${pkType} id);\n" +
            "}\n";

    /** PO 持久化对象模板：MyBatis-Plus 注解 + 字段定义 */
    private static final String PO_TEMPLATE =
            "package ${poPackage};\n" +
            "\n" +
            "#if(${hasBigDecimal})import java.math.BigDecimal;\n#end\n" +
            "#if(${hasLocalDate})import java.time.LocalDate;\n#end\n" +
            "#if(${hasLocalDateTime})import java.time.LocalDateTime;\n#end\n" +
            "#if(${hasLocalTime})import java.time.LocalTime;\n#end\n" +
            "import com.baomidou.mybatisplus.annotation.*;\n" +
            "import lombok.Data;\n" +
            "\n" +
            "@Data\n" +
            "@TableName(\"${tableName}\")\n" +
            "public class ${poClassName} {\n" +
            "\n" +
            "#foreach($col in ${columns})\n" +
            "#if(${col.primaryKey})    @TableId(type = IdType.AUTO)#{end}\n" +
            "    #if(${col.columnComment} && ${col.columnComment} != \"\")    #{if(${swagger})@Schema(description = \"${col.columnComment}\")#{else}// ${col.columnComment}#{end}\n" +
            "    #{end}\n" +
            "    private ${col.javaType} ${col.javaFieldName};\n" +
            "\n" +
            "#end\n" +
            "}\n";

    /** Mapper 接口模板：继承 BaseMapper */
    private static final String MAPPER_TEMPLATE =
            "package ${mapperPackage};\n" +
            "\n" +
            "import com.baomidou.mybatisplus.core.mapper.BaseMapper;\n" +
            "import ${poPackage}.${poClassName};\n" +
            "\n" +
            "public interface ${mapperName} extends BaseMapper<${poClassName}> {\n" +
            "}\n";

    /** PO Service 模板：继承 ServiceImpl 的基础服务类 */
    private static final String PO_SERVICE_TEMPLATE =
            "package ${servicePackage};\n" +
            "\n" +
            "import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;\n" +
            "import ${mapperPackage}.${mapperName};\n" +
            "import ${poPackage}.${poClassName};\n" +
            "import lombok.RequiredArgsConstructor;\n" +
            "import org.springframework.stereotype.Service;\n" +
            "\n" +
            "@Service\n" +
            "@RequiredArgsConstructor\n" +
            "public class ${serviceImplName} extends ServiceImpl<${mapperName}, ${poClassName}> {\n" +
            "}\n";

    /** Domain Service 模板：领域服务类，封装业务逻辑 */
    private static final String DOMAIN_SERVICE_TEMPLATE =
            "package ${domainServicePackage};\n" +
            "\n" +
            "#if(${hasBigDecimal})import java.math.BigDecimal;\n#end\n" +
            "#if(${hasLocalDate})import java.time.LocalDate;\n#end\n" +
            "#if(${hasLocalDateTime})import java.time.LocalDateTime;\n#end\n" +
            "#if(${hasLocalTime})import java.time.LocalTime;\n#end\n" +
            "import lombok.RequiredArgsConstructor;\n" +
            "import org.springframework.stereotype.Service;\n" +
            "import ${poPackage}.${poClassName};\n" +
            "import ${servicePackage}.${serviceImplName};\n" +
            "import java.util.List;\n" +
            "\n" +
            "@Service\n" +
            "@RequiredArgsConstructor\n" +
            "public class ${className}DomainService {\n" +
            "\n" +
            "    private final ${serviceImplName} ${variableName}Service;\n" +
            "\n" +
            "    public List<${poClassName}> list() {\n" +
            "        return ${variableName}Service.list();\n" +
            "    }\n" +
            "\n" +
            "    public ${poClassName} get(${pkType} id) {\n" +
            "        return ${variableName}Service.getById(id);\n" +
            "    }\n" +
            "\n" +
            "    public Boolean add(${poClassName} po) {\n" +
            "        return ${variableName}Service.save(po);\n" +
            "    }\n" +
            "\n" +
            "    public Boolean update(${poClassName} po) {\n" +
            "        return ${variableName}Service.updateById(po);\n" +
            "    }\n" +
            "\n" +
            "    public Boolean delete(${pkType} id) {\n" +
            "        return ${variableName}Service.removeById(id);\n" +
            "    }\n" +
            "}\n";

    /** Service 实现类模板：实现 API/Admin 接口，调用 Domain Service */
    private static final String SERVICE_IMPL_TEMPLATE =
            "package ${implPackage};\n" +
            "\n" +
            "import ${dtoReqPackage}.${reqDtoName};\n" +
            "import ${dtoResPackage}.${resDtoName};\n" +
            "import ${servicePackage}.${serviceClassName};\n" +
            "import ${domainServicePackage}.${className}DomainService;\n" +
            "import ${poPackage}.${poClassName};\n" +
            "import com.instancescale.model.api.response.ApiResult;\n" +
            "import lombok.RequiredArgsConstructor;\n" +
            "import org.springframework.stereotype.Service;\n" +
            "import java.util.List;\n" +
            "\n" +
            "@Service\n" +
            "@RequiredArgsConstructor\n" +
            "public class ${implClassName} implements ${serviceClassName} {\n" +
            "\n" +
            "    private final ${className}DomainService ${variableName}DomainService;\n" +
            "\n" +
            "    @Override\n" +
            "    public ApiResult<List<${resDtoName}>> list(${reqDtoName} req) {\n" +
            "        List<${poClassName}> list = ${variableName}DomainService.list();\n" +
            "        return ApiResult.success(list.stream().map(this::to${suffix}ResDTO).toList());\n" +
            "    }\n" +
            "\n" +
            "    @Override\n" +
            "    public ApiResult<${resDtoName}> get(${pkType} id) {\n" +
            "        ${poClassName} po = ${variableName}DomainService.get(id);\n" +
            "        return ApiResult.success(to${suffix}ResDTO(po));\n" +
            "    }\n" +
            "\n" +
            "    @Override\n" +
            "    public ApiResult<Boolean> add(${reqDtoName} req) {\n" +
            "        ${poClassName} po = new ${poClassName}();\n" +
            "        ${variableName}DomainService.add(po);\n" +
            "        return ApiResult.success(true);\n" +
            "    }\n" +
            "\n" +
            "    @Override\n" +
            "    public ApiResult<Boolean> update(${reqDtoName} req) {\n" +
            "        ${poClassName} po = new ${poClassName}();\n" +
            "        ${variableName}DomainService.update(po);\n" +
            "        return ApiResult.success(true);\n" +
            "    }\n" +
            "\n" +
            "    @Override\n" +
            "    public ApiResult<Boolean> delete(${pkType} id) {\n" +
            "        return ApiResult.success(${variableName}DomainService.delete(id));\n" +
            "    }\n" +
            "\n" +
            "    private ${resDtoName} to${suffix}ResDTO(${poClassName} po) {\n" +
            "        ${resDtoName} dto = new ${resDtoName}();\n" +
            "#foreach($col in ${columns})\n" +
            "        dto.set${col.capFieldName}(po.get${col.capFieldName}());\n" +
            "#end\n" +
            "        return dto;\n" +
            "    }\n" +
            "}\n";

    /** Controller 模板：RESTful 接口控制器 */
    private static final String CONTROLLER_TEMPLATE =
            "package ${controllerPackage};\n" +
            "\n" +
            "import ${servicePackage}.${serviceClassName};\n" +
            "import ${dtoReqPackage}.${reqDtoName};\n" +
            "import ${dtoResPackage}.${resDtoName};\n" +
            "import com.instancescale.model.api.response.ApiResult;\n" +
            "import lombok.RequiredArgsConstructor;\n" +
            "import org.springframework.web.bind.annotation.*;\n" +
            "import java.util.List;\n" +
            "\n" +
            "@RestController\n" +
            "@RequestMapping(\"${mappingPrefix}\")\n" +
            "@RequiredArgsConstructor\n" +
            "public class ${className}${controllerSuffix}Controller {\n" +
            "\n" +
            "    private final ${serviceClassName} ${variableName}${controllerSuffix}Service;\n" +
            "\n" +
            "    @GetMapping(\"/list\")\n" +
            "    public ApiResult<List<${resDtoName}>> list(${reqDtoName} req) {\n" +
            "        return ${variableName}${controllerSuffix}Service.list(req);\n" +
            "    }\n" +
            "\n" +
            "    @GetMapping(\"/{id}\")\n" +
            "    public ApiResult<${resDtoName}> get(@PathVariable ${pkType} id) {\n" +
            "        return ${variableName}${controllerSuffix}Service.get(id);\n" +
            "    }\n" +
            "\n" +
            "    @PostMapping\n" +
            "    public ApiResult<Boolean> add(@RequestBody ${reqDtoName} req) {\n" +
            "        return ${variableName}${controllerSuffix}Service.add(req);\n" +
            "    }\n" +
            "\n" +
            "    @PutMapping\n" +
            "    public ApiResult<Boolean> update(@RequestBody ${reqDtoName} req) {\n" +
            "        return ${variableName}${controllerSuffix}Service.update(req);\n" +
            "    }\n" +
            "\n" +
            "    @DeleteMapping(\"/{id}\")\n" +
            "    public ApiResult<Boolean> delete(@PathVariable ${pkType} id) {\n" +
            "        return ${variableName}${controllerSuffix}Service.delete(id);\n" +
            "    }\n" +
            "}\n";

    /** MyBatis XML 映射文件模板：ResultMap 定义 */
    private static final String XML_TEMPLATE =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
            "<!DOCTYPE mapper PUBLIC \"-//mybatis.org//DTD Mapper 3.0//EN\" \"http://mybatis.org/dtd/mybatis-3-mapper.dtd\">\n" +
            "<mapper namespace=\"${mapperPackage}.${mapperName}\">\n" +
            "\n" +
            "    <resultMap id=\"BaseResultMap\" type=\"${poPackage}.${poClassName}\">\n" +
            "#foreach($col in ${columns})\n" +
            "        <result column=\"${col.columnName}\" property=\"${col.javaFieldName}\" />\n" +
            "#end\n" +
            "    </resultMap>\n" +
            "\n" +
            "</mapper>\n";

    /** application.yml 配置文件模板：数据源 + MyBatis-Plus 配置 */
    private static final String APPLICATION_YML_TEMPLATE =
            "server:\n" +
            "  port: 8080\n" +
            "\n" +
            "spring:\n" +
            "  application:\n" +
            "    name: instancescale-template\n" +
            "  datasource:\n" +
            "    url: jdbc:postgresql://localhost:5432/instancescale\n" +
            "    username: postgres\n" +
            "    password: ${DB_PASSWORD:instancescale}\n" +
            "    driver-class-name: org.postgresql.Driver\n" +
            "\n" +
            "mybatis-plus:\n" +
            "  mapper-locations: classpath:mapper/*.xml\n" +
            "  type-aliases-package: com.instancescale.template.persistence.po\n";
}
