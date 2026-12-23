package com.instancescale.file.health;

import com.instancescale.file.config.MinIOConfigProperties;
import io.minio.BucketExistsArgs;
import io.minio.MinioClient;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

/**
 * MinIO 连通性检查。桶不存在时也视为可用，首次上传会自动创建。
 */
public class MinioHealthIndicator implements HealthIndicator {

    private final MinioClient minioClient;
    private final MinIOConfigProperties properties;

    public MinioHealthIndicator(MinioClient minioClient, MinIOConfigProperties properties) {
        this.minioClient = minioClient;
        this.properties = properties;
    }

    @Override
    public Health health() {
        try {
            boolean exists = minioClient.bucketExists(
                    BucketExistsArgs.builder().bucket(properties.getBucket()).build());
            return Health.up().withDetail("bucket", properties.getBucket()).withDetail("bucketExists", exists).build();
        } catch (Exception ex) {
            return Health.down().withDetail("reason", ex.getMessage()).build();
        }
    }
}
