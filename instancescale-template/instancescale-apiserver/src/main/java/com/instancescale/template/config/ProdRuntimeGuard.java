package com.instancescale.template.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 生产启动检查：默认口令、演示字段密钥直接拒绝启动。打开明文身份头时还必须配置网关令牌。
 */
@Component
@Profile("prod")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ProdRuntimeGuard implements ApplicationRunner {

    static final String LOCAL_DEFAULT = "instancescale";
    static final String DEMO_FIELD_KEY = "gpH04CwivnR23vl817R3ZNnVerkgGk/SS2LLx86N4dY=";

    private final Environment environment;

    public ProdRuntimeGuard(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        rejectDefault("spring.datasource.password", "DB_PASSWORD");
        rejectDefault("spring.data.redis.password", "REDIS_PASSWORD");
        rejectDefault("instancescale.file.minio.access-key", "MINIO_ACCESS_KEY");
        rejectDefault("instancescale.file.minio.secret-key", "MINIO_SECRET_KEY");
        String fieldKey = environment.getProperty("instancescale.template.field-key");
        if (!StringUtils.hasText(fieldKey) || fieldKey.startsWith("<") || DEMO_FIELD_KEY.equals(fieldKey)) {
            throw new IllegalStateException("prod 环境必须设置独立的 TEMPLATE_FIELD_KEY");
        }
        boolean bindUserNoHeader = environment.getProperty(
                "instancescale.security.bind-user-no-header", Boolean.class, false);
        if (Boolean.TRUE.equals(bindUserNoHeader)
                && !StringUtils.hasText(environment.getProperty("instancescale.security.gateway-token"))) {
            throw new IllegalStateException("prod 环境打开 bind-user-no-header 时必须设置 INSTANCESCALE_SECURITY_GATEWAY_TOKEN");
        }
        if (environment.getProperty("instancescale.template.demo-login-enabled", Boolean.class, false)) {
            throw new IllegalStateException("prod 环境必须关闭演示账号登录");
        }
    }

    private void rejectDefault(String property, String envName) {
        String value = environment.getProperty(property);
        if (!StringUtils.hasText(value) || LOCAL_DEFAULT.equals(value)) {
            throw new IllegalStateException("prod 环境必须设置独立的 " + envName + "，不能使用本地默认值");
        }
    }
}
