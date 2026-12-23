package com.instancescale.template;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * InstanceScale Template 应用启动类。
 * <p>
 * Spring Boot 入口，启动后可访问：
 * - API 文档: http://localhost:8080/doc.html
 * - 健康检查: http://localhost:8080/actuator/health
 * - Prometheus: http://localhost:8080/actuator/prometheus
 * </p>
 */
@SpringBootApplication
@EnableScheduling
public class ApiServer {

    public static void main(String[] args) {
        SpringApplication.run(ApiServer.class, args);
    }
}
