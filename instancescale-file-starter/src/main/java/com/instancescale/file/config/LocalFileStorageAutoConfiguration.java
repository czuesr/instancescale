package com.instancescale.file.config;

import com.instancescale.file.service.FileStorageService;
import com.instancescale.file.service.impl.LocalFileStorageService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import java.nio.file.Path;

/**
 * MinIO 未启用时的本地磁盘兜底，避免业务侧空 FileStorageService。
 */
@AutoConfiguration
@EnableConfigurationProperties({LocalFileStorageProperties.class, FilePolicyProperties.class})
@ConditionalOnMissingBean(FileStorageService.class)
public class LocalFileStorageAutoConfiguration {

    @Bean(name = "localFileStorageService")
    public FileStorageService localFileStorageService(LocalFileStorageProperties properties,
                                                      FilePolicyProperties policy) {
        Path base = Path.of(properties.getBaseDir()).toAbsolutePath().normalize();
        return new LocalFileStorageService(base, policy);
    }
}
