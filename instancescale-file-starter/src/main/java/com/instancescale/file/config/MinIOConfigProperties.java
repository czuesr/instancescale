package com.instancescale.file.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.io.Serializable;

/**
 * MinIO 文件存储配置属性类
 *
 * <p>通过 instancescale.file.minio 前缀在 application.yml 中配置 MinIO 连接参数。</p>
 *
 * <p>配置示例：</p>
 * <pre>
 * instancescale:
 *   file:
 *     minio:
 *       access-key: your-access-key
 *       secret-key: your-secret-key
 *       bucket: your-bucket
 *       endpoint: http://localhost:9000
 *       read-path: http://localhost:9000
 * </pre>
 *
 * <p>字段说明：</p>
 * <ul>
 *   <li><b>accessKey / secretKey</b> - MinIO 访问凭证</li>
 *   <li><b>bucket</b> - 默认存储桶名称</li>
 *   <li><b>endpoint</b> - MinIO 服务地址（含协议头）</li>
 *   <li><b>readPath</b> - 文件访问路径前缀（用于拼接完整 URL）</li>
 * </ul>
 */
@Data
@ConfigurationProperties(prefix = "instancescale.file.minio")
public class MinIOConfigProperties implements Serializable {

    /** MinIO Access Key（访问凭证） */
    private String accessKey;

    /** MinIO Secret Key（访问凭证） */
    private String secretKey;

    /** 默认存储桶名称 */
    private String bucket;

    /** MinIO 服务端点地址（如 http://localhost:9000） */
    private String endpoint;

    /** 文件访问路径前缀（用于拼接完整的文件访问 URL） */
    private String readPath;
}
