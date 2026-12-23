package com.instancescale.common.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.util.StringUtils;

/**
 * 让 PostgreSQL / MySQL 会话按 UTC 解释 {@code CURRENT_TIMESTAMP} 与 {@code now()}。
 * <p>
 * JDBC URL 上的 {@code options=-c TimeZone=UTC} 在部分驱动组合下不会生效，
 * 因此在连接初始化时显式设置会话时区，避免 Java UTC 写入与 SQL now() 混出本地时间。
 * </p>
 */
@AutoConfiguration
@ConditionalOnClass(HikariDataSource.class)
public class UtcJdbcAutoConfiguration implements BeanPostProcessor {

    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) throws BeansException {
        if (bean instanceof HikariDataSource hikari) {
            applyUtcSession(hikari);
        }
        return bean;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        if (bean instanceof HikariDataSource hikari) {
            applyUtcSession(hikari);
        }
        return bean;
    }

    static void applyUtcSession(HikariDataSource hikari) {
        String sql = utcInitSql(hikari.getJdbcUrl());
        if (sql == null) {
            return;
        }
        String existing = hikari.getConnectionInitSql();
        if (!StringUtils.hasText(existing)) {
            hikari.setConnectionInitSql(sql);
            return;
        }
        if (!existing.toUpperCase().contains("TIME ZONE") && !existing.toLowerCase().contains("time_zone")) {
            hikari.setConnectionInitSql(existing + "; " + sql);
        }
    }

    static String utcInitSql(String jdbcUrl) {
        if (!StringUtils.hasText(jdbcUrl)) {
            return null;
        }
        String url = jdbcUrl.toLowerCase();
        if (url.contains("postgresql")) {
            return "SET TIME ZONE 'UTC'";
        }
        if (url.contains("mysql") || url.contains("mariadb")) {
            return "SET time_zone = '+00:00'";
        }
        return null;
    }
}
