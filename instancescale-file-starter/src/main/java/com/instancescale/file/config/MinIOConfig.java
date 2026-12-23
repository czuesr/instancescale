package com.instancescale.file.config;

import com.instancescale.file.service.FileStorageService;
import com.instancescale.file.service.impl.MinIOFileStorageService;
import io.minio.MinioClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * MinIO 文件存储自动配置类
 *
 * <p>Spring Boot 自动配置入口，负责创建 MinioClient 和 MinIOFileStorageService Bean。
 * 仅当 classpath 中存在 MinioClient 类（即引入了 minio 依赖）时生效。</p>
 *
 * <p>创建的 Bean：</p>
 * <ul>
 *   <li><b>MinioClient</b> - MinIO 客户端实例，使用 MinIOConfigProperties 中的凭证和端点配置</li>
 *   <li><b>FileStorageService</b> - 文件存储服务实现（MinIOFileStorageService），
 *       仅在没有其他 FileStorageService Bean 时创建</li>
 * </ul>
 *
 * <p>条件注解说明：</p>
 * <ul>
 *   <li>@ConditionalOnClass(MinioClient.class) - 仅在 MinIO SDK 可用时生效</li>
 *   <li>@ConditionalOnMissingBean - 避免重复创建，支持用户自定义覆盖</li>
 * </ul>
 */
@AutoConfiguration(before = LocalFileStorageAutoConfiguration.class)
@ConditionalOnClass(MinioClient.class)
@ConditionalOnProperty(prefix = "instancescale.file.minio", name = "endpoint")
@EnableConfigurationProperties({MinIOConfigProperties.class, OSSConfigProperties.class, FilePolicyProperties.class})
public class MinIOConfig {

    /**
     * 创建 MinioClient Bean
     *
     * <p>使用 MinIOConfigProperties 中的 accessKey、secretKey 和 endpoint
     * 构建 MinIO 客户端连接。</p>
     *
     * @param minIOConfigProperties MinIO 配置属性
     * @return MinioClient 实例
     */
    @Bean
    @ConditionalOnMissingBean
    public MinioClient buildMinioClient(MinIOConfigProperties minIOConfigProperties) {
        return MinioClient
                .builder()
                .credentials(minIOConfigProperties.getAccessKey(), minIOConfigProperties.getSecretKey())
                .endpoint(minIOConfigProperties.getEndpoint())
                .build();
    }

    /**
     * 创建文件存储服务 Bean
     *
     * <p>将 MinioClient 和 MinIOConfigProperties 注入到 MinIOFileStorageService，
     * 提供统一的文件上传/下载/删除接口。</p>
     *
     * @param minioClient            MinIO 客户端实例
     * @param minIOConfigProperties  MinIO 配置属性
     * @return FileStorageService 实例（MinIOFileStorageService）
     */
    @Bean(name = "minIOFileStorageService")
    @ConditionalOnMissingBean(FileStorageService.class)
    public FileStorageService fileStorageService(MinioClient minioClient,
                                                 MinIOConfigProperties minIOConfigProperties,
                                                 FilePolicyProperties filePolicy) {
        return new MinIOFileStorageService(minioClient, minIOConfigProperties, filePolicy);
    }

    @Bean
    @ConditionalOnClass(name = "org.springframework.boot.health.contributor.HealthIndicator")
    @ConditionalOnMissingBean(name = "minioHealthIndicator")
    public com.instancescale.file.health.MinioHealthIndicator minioHealthIndicator(
            MinioClient minioClient, MinIOConfigProperties properties) {
        return new com.instancescale.file.health.MinioHealthIndicator(minioClient, properties);
    }
}
