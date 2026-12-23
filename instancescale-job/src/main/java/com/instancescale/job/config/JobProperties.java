package com.instancescale.job.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 任务配置：{@code instancescale.job.*}。
 * <p>{@code mode=local}（默认）扫描 {@code @AutoJob}；{@code mode=xxl} 启用 XXL 执行器。</p>
 */
@ConfigurationProperties(prefix = "instancescale.job")
public class JobProperties {

    private String mode = "local";
    private int localPoolSize = 4;
    private String adminAddresses;
    private String accessToken;
    private String appname;
    private String port = "9999";
    private String logPath = "/data/applogs/xxl-job/jobhandler";
    private String logRetentionDays = "30";

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public int getLocalPoolSize() {
        return localPoolSize;
    }

    public void setLocalPoolSize(int localPoolSize) {
        this.localPoolSize = localPoolSize;
    }

    public String getAdminAddresses() {
        return adminAddresses;
    }

    public void setAdminAddresses(String adminAddresses) {
        this.adminAddresses = adminAddresses;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public void setAccessToken(String accessToken) {
        this.accessToken = accessToken;
    }

    public String getAppname() {
        return appname;
    }

    public void setAppname(String appname) {
        this.appname = appname;
    }

    public String getPort() {
        return port;
    }

    public void setPort(String port) {
        this.port = port;
    }

    public String getLogPath() {
        return logPath;
    }

    public void setLogPath(String logPath) {
        this.logPath = logPath;
    }

    public String getLogRetentionDays() {
        return logRetentionDays;
    }

    public void setLogRetentionDays(String logRetentionDays) {
        this.logRetentionDays = logRetentionDays;
    }
}
