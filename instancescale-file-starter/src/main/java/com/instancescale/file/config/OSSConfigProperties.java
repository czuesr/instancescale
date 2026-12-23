package com.instancescale.file.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.io.Serializable;

/**
 * 阿里云 OSS 配置属性类
 *
 * <p>通过 instancescale.file.oss 前缀在 application.yml 中配置阿里云 OSS 相关参数。
 * 注意：当前模块主要使用 MinIO 实现，此类可能用于兼容阿里云 OSS 场景。</p>
 *
 * <p>配置示例：</p>
 * <pre>
 * instancescale:
 *   file:
 *     oss:
 *       access-key: your-access-key
 *       secret-key: your-secret-key
 *       bucket: your-bucket
 *       endpoint: https://oss-cn-hangzhou.aliyuncs.com
 *       read-path: https://your-bucket.oss-cn-hangzhou.aliyuncs.com
 * </pre>
 */
@Data
@ConfigurationProperties(prefix = "instancescale.file.oss")
public class OSSConfigProperties implements Serializable {

    /** 阿里云 OSS Access Key */
    private String accessKey;

    /** 阿里云 OSS Secret Key */
    private String secretKey;

    /** 存储桶名称 */
    private String bucket;

    /** OSS 端点地址（如 https://oss-cn-hangzhou.aliyuncs.com） */
    private String endpoint;

    /** 文件访问路径前缀（用于拼接完整的文件访问 URL） */
    private String readPath;
}
