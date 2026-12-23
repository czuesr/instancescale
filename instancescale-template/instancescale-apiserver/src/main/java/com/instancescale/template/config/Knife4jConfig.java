package com.instancescale.template.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Knife4j / Swagger API 文档配置。
 * <p>
 * 按接口路径分组，方便查看不同类型的 API。
 * </p>
 */
@Configuration
public class Knife4jConfig {

    @Bean
    public OpenAPI templateOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("InstanceScale Template API")
                        .description("开箱模板：登录令牌、商品、订单与本地消息")
                        .version("1.0.0"))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("opaque")
                                .description("登录接口返回的访问令牌")));
    }

    @Bean
    public GroupedOpenApi api() {
        return GroupedOpenApi.builder()
                .group("api")
                .packagesToScan("com.instancescale.template.rest.api",
                        "com.instancescale.template.rest.product",
                        "com.instancescale.template.rest.order",
                        "com.instancescale.template.rest.file")
                .pathsToMatch("/api/**")
                .build();
    }

    @Bean
    public GroupedOpenApi feign() {
        return GroupedOpenApi.builder()
                .group("feign")
                .packagesToScan("com.instancescale.template.rest.feign")
                .pathsToMatch("/feign/**")
                .build();
    }
}
