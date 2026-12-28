# Spring Boot 升级说明

当前基线：`Spring Boot 4.1.4` + `Spring Cloud 2025.1.6`（Oakwood）+ `Spring Cloud Alibaba 2025.1.0.0`。JDK 17，产物按 17 编译。

上一基线是 `Spring Boot 3.4.13` + `Spring Cloud 2024.0.2`。该组合的开源支持已经结束，仓库已完成到 4.1.4 的迁移与回归。

## 为什么是 4.1.4

| 组件 | 当前版本 | 原因 |
|---|---|---|
| Spring Boot | **4.1.4** | 4.1 线最新补丁，OSS 支持到 **2027-07-31** |
| Spring Cloud | **2025.1.6** | Oakwood，官方矩阵覆盖 Boot **4.0.x / 4.1.x**（4.1 从 2025.1.2 起） |
| Spring Cloud Alibaba | **2025.1.0.0** | Maven Central 上 Boot 4 线的 GA。本仓库在 Boot 4.1.4 上完成编译、测试和 Nacos 3.1.1 验收 |
| JDK | **17**（可跑 21） | Boot 4.1 支持 17–26；CI 使用 17 |

配套关系（2026-12）：

- Boot 4.0：OSS 到 2026-12-31，不作为新基线。
- Boot 4.1 + Cloud 2025.1：当前构建线。
- Boot 4.2 + Cloud 2026.0：支持窗口更长（OSS 到 2027-12-31），等 SCA 与运行时验收稳定后再评估。
- 停在 3.4 / 3.5：已无 OSS 安全补丁。

## 本次迁移要点

从 3.4 升到 4.1 时已处理的破坏性变更：

- Starter 更名：`spring-boot-starter-web` → `spring-boot-starter-webmvc`；`spring-boot-starter-aop` → `spring-boot-starter-aspectj`。
- RestTemplate / RestClient：`RestTemplateCustomizer` 迁到 `org.springframework.boot.restclient`。只有需要 RestTemplate / RestClient 透传时才加 `spring-boot-starter-restclient`；仅 Servlet 入站 Trace 不需要它。
- Jackson 3：实现类改用 `tools.jackson.*`，注解仍用 `com.fasterxml.jackson.annotation`。自定义序列化走 `JsonMapper.builder()`、`ValueSerializer` / `ValueDeserializer`。
- Actuator 健康检查包名改为 `org.springframework.boot.health.contributor`；指标定制器迁到 `org.springframework.boot.micrometer.metrics.autoconfigure`。
- `EnvironmentPostProcessor` 使用 `org.springframework.boot.EnvironmentPostProcessor`，`spring.factories` 同步改 key。
- Redis JSON 序列化改为 `JacksonJsonRedisSerializer`。
- MyBatis-Plus **3.5.19** + `mybatis-plus-spring-boot4-starter`。`IService` / `ServiceImpl` / `MybatisSqlSessionFactoryBean` 迁到 `com.baomidou.mybatisplus.spring.*`；分页插件需要 `mybatis-plus-jsqlparser`。
- Knife4j 使用 `knife4j-openapi3-boot4-spring-boot-starter` 5.0.0。
- Spring AI 2.0.4、Spring AI Alibaba 2.0.3.0；MCP 请求定制改为 `httpRequestCustomizer`。

## 回归结果

- `mvn -B -Pall test`：71 个测试类，216 个测试，0 失败，0 错误，0 跳过。
- `mvn -B -Pall install -DskipTests`：成功。
- `mvn -B -f instancescale-template/pom.xml test package`：模板 19 个测试通过，打包成功。
- 本次本地回归使用 JDK 21；CI 仍固定 JDK 17。
- 本机已验收 Nacos 3.1.1 三节点集群和模板双实例。网关集群路由仍需消费方环境验证。

## 兼容范围

本仓库的验证基线是 Spring Boot **4.1.4**、Spring Cloud **2025.1.6**、Spring Cloud Alibaba **2025.1.0.0**、JDK 17。这条组合已经通过编译、单测、模板测试，以及 Nacos 3.1.1 三节点的 Discovery/Config 验收。

Spring Cloud 官方矩阵覆盖 Boot 4.0.x / 4.1.x。SCA 官方兼容表仍写 Boot 4.0.x。这里采用 4.1.4，依据是本仓库的回归结果。Boot 4.0 的 OSS 支持到 2026-12-31，不作为新项目基线。

Feign 熔断使用 `resilience4j-spring-boot4` 2.4.0。`instancescale-feign` 不再引入 Spring Cloud 2025.1 的 circuitbreaker starter，因此框架自身不会带入 `resilience4j-spring-boot3`。

Spring Cloud 2025.1.6 的 BOM 会把多数 Resilience4j 构件管理在 2.3.0，并且不管理 `resilience4j-spring-boot4`。消费方如果自己导入 Spring Cloud BOM，需要先导入 `resilience4j-bom` 2.4.0，或者直接使用 `instancescale-parent`。模板已经按这个顺序导入。

## 以后若升 4.2

1. Boot 与 Cloud 必须一起升：4.2.x 对应 Cloud 2026.0.x。
2. 先确认 SCA 对 Boot 4.2 有 GA，再改 BOM。
3. 全量 `mvn -Pall test`，再编模板；重点回归 Feign、Actuator/Prometheus、Redis、MyBatis-Plus。
4. 更新 `FRAMEWORK-STATUS.md`、README 版本表和 CHANGELOG。
