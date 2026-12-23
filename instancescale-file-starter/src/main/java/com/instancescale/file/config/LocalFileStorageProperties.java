package com.instancescale.file.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 本地文件存储配置：{@code instancescale.file.local.base-dir}。
 */
@Data
@ConfigurationProperties(prefix = "instancescale.file.local")
public class LocalFileStorageProperties {

    /** 本地根目录，默认 ./data/media */
    private String baseDir = "./data/media";
}
