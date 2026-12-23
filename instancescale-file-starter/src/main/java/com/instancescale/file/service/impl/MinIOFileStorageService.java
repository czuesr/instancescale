package com.instancescale.file.service.impl;

import com.instancescale.file.config.FilePolicy;
import com.instancescale.file.config.FilePolicyProperties;
import com.instancescale.file.config.MinIOConfigProperties;
import com.instancescale.file.constant.FileNameConstant;
import com.instancescale.file.service.FileStorageService;
import io.minio.BucketExistsArgs;
import io.minio.DeleteBucketPolicyArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.*;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * MinIO 文件存储服务实现
 *
 * <p>基于 MinIO 对象存储的文件上传、下载、删除实现。
 * 所有文件按 {dirPath}/{yyyy/MM/dd}/{filename} 的路径结构存储，
 * 按日期自动分目录，便于管理和清理。</p>
 *
 * <p>上传流程：</p>
 * <ol>
 *   <li>根据 dirPath 和当前日期构建存储路径（如 avatar/2025/01/15/photo.jpg）</li>
 *   <li>根据文件类型设置正确的 Content-Type</li>
 *   <li>通过 MinIO SDK 的 putObject 方法上传文件</li>
 *   <li>拼接完整的文件访问 URL 并返回</li>
 * </ol>
 *
 * <p>下载流程：从 MinIO 获取文件流，按流写入本地文件，不把整文件读进内存。</p>
 *
 * <p>删除流程：解析 URL 中的 bucket 和 object key，调用 MinIO SDK 删除。</p>
 */
@Slf4j
public class MinIOFileStorageService implements FileStorageService {

    private final MinioClient minioClient;
    private final MinIOConfigProperties minIOConfigProperties;
    private final FilePolicyProperties filePolicy;

    public MinIOFileStorageService(MinioClient minioClient, MinIOConfigProperties minIOConfigProperties) {
        this(minioClient, minIOConfigProperties, new FilePolicyProperties());
    }

    public MinIOFileStorageService(MinioClient minioClient,
                                   MinIOConfigProperties minIOConfigProperties,
                                   FilePolicyProperties filePolicy) {
        this.minioClient = minioClient;
        this.minIOConfigProperties = minIOConfigProperties;
        this.filePolicy = filePolicy == null ? new FilePolicyProperties() : filePolicy;
    }

    /** 路径分隔符 */
    private final static String separator = "/";

    /**
     * 构建文件存储路径
     *
     * <p>路径格式：{dirPath}/{yyyy/MM/dd}/{filename}</p>
     *
     * <p>示例：</p>
     * <ul>
     *   <li>dirPath="avatar", filename="photo.jpg" -> "avatar/2025/01/15/photo.jpg"</li>
     *   <li>dirPath=null, filename="doc.pdf" -> "2025/01/15/doc.pdf"</li>
     * </ul>
     *
     * @param dirPath  目录前缀（可为 null 或空）
     * @param filename 文件名（含扩展名）
     * @return 完整的存储路径
     */
    public String builderFilePath(String dirPath, String filename) {
        StringBuilder stringBuilder = new StringBuilder(50);
        // 添加目录前缀
        if (!StringUtils.isEmpty(dirPath)) {
            stringBuilder.append(dirPath).append(separator);
        }
        // 添加日期目录（yyyy/MM/dd，按 UTC，避免宿主机时区把同一天拆到两个目录）
        stringBuilder.append(LocalDate.now(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyy/MM/dd")))
                .append(separator);
        // 添加文件名
        stringBuilder.append(FilePolicy.storedFilename(filename));
        return stringBuilder.toString();
    }

    /**
     * 上传图片文件
     *
     * <p>按文件扩展名解析图片 Content-Type，并走上传白名单。</p>
     *
     * @param prefix      文件前缀（目录路径）
     * @param filename    文件名（含扩展名）
     * @param inputStream 文件输入流
     * @return 文件完整访问路径（如 http://localhost:9000/bucket/avatar/2025/01/15/photo.jpg）
     */
    @Override
    public String uploadImgFile(String prefix, String filename, InputStream inputStream) {
        FilePolicy.assertImage(filename);
        String fileType = FilePolicy.resolveContentType(filename);
        FilePolicy.assertAllowed(filePolicy, filename, fileType);
        String filePath = builderFilePath(prefix, filename);
        try {
            ensureBucket();
            PutObjectArgs putObjectArgs = PutObjectArgs.builder()
                    .object(filePath)
                    .contentType(fileType)
                    .bucket(minIOConfigProperties.getBucket())
                    .stream(limited(inputStream), -1L, 10L * 1024 * 1024)
                    .build();
            // 执行上传
            minioClient.putObject(putObjectArgs);
            // 拼接完整的访问 URL
            StringBuilder urlPath = new StringBuilder(minIOConfigProperties.getReadPath());
            urlPath.append(separator + minIOConfigProperties.getBucket());
            urlPath.append(separator);
            urlPath.append(filePath);
            return urlPath.toString();
        } catch (Exception ex) {
            log.error("minio put file error.", ex);
            throw new RuntimeException("上传文件失败");
        }
    }

    /**
     * 上传 HTML 文件
     *
     * <p>Content-Type 固定为 text/html。</p>
     *
     * @param prefix      文件前缀（目录路径）
     * @param filename    文件名（含扩展名）
     * @param inputStream 文件输入流
     * @return 文件完整访问路径
     */
    @Override
    public String uploadHtmlFile(String prefix, String filename, InputStream inputStream) {
        FilePolicy.assertHtml(filename);
        FilePolicy.assertAllowed(filePolicy, filename, "text/html");
        String filePath = builderFilePath(prefix, filename);
        try {
            ensureBucket();
            PutObjectArgs putObjectArgs = PutObjectArgs.builder()
                    .object(filePath)
                    .contentType("text/html")
                    .bucket(minIOConfigProperties.getBucket())          // 存储桶
                    .stream(limited(inputStream), -1L, 10L * 1024 * 1024)   // 流式上传
                    .build();
            minioClient.putObject(putObjectArgs);
            // 拼接完整访问 URL
            StringBuilder urlPath = new StringBuilder(minIOConfigProperties.getReadPath());
            urlPath.append(separator + minIOConfigProperties.getBucket());
            urlPath.append(separator);
            urlPath.append(filePath);
            return urlPath.toString();
        } catch (Exception ex) {
            log.error("minio put file error.", ex);
            throw new RuntimeException("上传文件失败");
        }
    }

    /**
     * 上传通用文件（自动识别 MIME 类型）
     *
     * <p>根据文件扩展名从 FileNameConstant.MIME_TYPES 中查找对应的 MIME 类型。
     * 不支持的扩展名会抛出异常。</p>
     *
     * @param prefix      文件前缀（目录路径）
     * @param filename    文件名（含扩展名）
     * @param inputStream 文件输入流
     * @return 文件完整访问路径
     * @throws RuntimeException 不支持的文件类型时抛出
     */
    @Override
    public String uploadFile(String prefix, String filename, InputStream inputStream) {
        String fileType = FilePolicy.resolveContentType(filename);
        FilePolicy.assertAllowed(filePolicy, filename, fileType);

        String filePath = builderFilePath(prefix, filename);
        try {
            ensureBucket();
            PutObjectArgs putObjectArgs = PutObjectArgs.builder()
                    .object(filePath)
                    .contentType(fileType)
                    .bucket(minIOConfigProperties.getBucket())          // 存储桶
                    .stream(limited(inputStream), -1L, 10L * 1024 * 1024)   // 流式上传
                    .build();
            minioClient.putObject(putObjectArgs);
            // 拼接完整访问 URL
            StringBuilder urlPath = new StringBuilder(minIOConfigProperties.getReadPath());
            urlPath.append(separator + minIOConfigProperties.getBucket());
            urlPath.append(separator);
            urlPath.append(filePath);
            return urlPath.toString();
        } catch (Exception ex) {
            log.error("minio put file error.", ex);
            throw new RuntimeException("上传文件失败");
        }
    }

    /**
     * 上传自定义 MIME 类型的文件
     *
     * <p>允许调用方显式指定 Content-Type，适用于特殊文件类型场景。</p>
     *
     * @param prefix      文件前缀（目录路径）
     * @param filename    文件名（含扩展名）
     * @param fileType    自定义 MIME 类型，如 "text/html"、"application/pdf"
     * @param inputStream 文件输入流
     * @return 文件完整访问路径
     */
    public String uploadCustomFile(String prefix, String filename, String fileType, InputStream inputStream) {
        FilePolicy.assertAllowed(filePolicy, filename, fileType);
        String resolvedType = FilePolicy.resolveContentType(filename);
        String filePath = builderFilePath(prefix, filename);
        try {
            ensureBucket();
            PutObjectArgs putObjectArgs = PutObjectArgs.builder()
                    .object(filePath)
                    .contentType(resolvedType)
                    .bucket(minIOConfigProperties.getBucket())
                    .stream(limited(inputStream), -1L, 10L * 1024 * 1024)
                    .build();
            minioClient.putObject(putObjectArgs);
            // 拼接完整访问 URL
            StringBuilder urlPath = new StringBuilder(minIOConfigProperties.getReadPath());
            urlPath.append(separator + minIOConfigProperties.getBucket());
            urlPath.append(separator);
            urlPath.append(filePath);
            return urlPath.toString();
        } catch (Exception ex) {
            log.error("minio put file error.", ex);
            throw new RuntimeException("上传文件失败");
        }
    }

    /**
     * 删除 MinIO 中的文件
     *
     * <p>从完整 URL 中解析出 bucket 和 object key，执行删除操作。
     * URL 格式：{endpoint}/{bucket}/{objectPath}</p>
     *
     * @param pathUrl 文件完整访问路径
     */
    @Override
    public void delete(String pathUrl) {
        if (pathUrl == null || pathUrl.isBlank()) {
            throw new IllegalArgumentException("MinIO pathUrl must not be blank");
        }
        String[] object = parseObject(pathUrl);
        String bucket = object[0];
        String filePath = object[1];
        // 构建删除参数并执行删除
        RemoveObjectArgs removeObjectArgs = RemoveObjectArgs.builder().bucket(bucket).object(filePath).build();
        try {
            minioClient.removeObject(removeObjectArgs);
        } catch (Exception e) {
            log.error("minio remove file error. pathUrl:{}", pathUrl, e);
            throw new IllegalStateException("Failed to delete MinIO object: " + pathUrl, e);
        }
    }

    /**
     * 下载文件到本地指定路径
     *
     * <p>下载流程：</p>
     * <ol>
     *   <li>从 URL 中解析 bucket 和 object key</li>
     *   <li>通过 MinIO SDK 获取文件输入流</li>
     *   <li>按流写入本地文件系统</li>
     * </ol>
     *
     * <p>资源管理：使用 try-with-resources 确保 InputStream 和 FileOutputStream 正确关闭。</p>
     *
     * @param pathUrl      文件完整访问路径
     * @param fileSavePath 本地保存路径
     * @return 下载成功描述
     * @throws RuntimeException 下载失败时抛出
     */
    @Override
    public String downLoadFile(String pathUrl, String fileSavePath) {
        String[] object = parseObject(pathUrl);
        String filePath = object[1];

        // 使用 try-with-resources 确保流正确关闭
        try (InputStream inputStream = minioClient.getObject(
                     GetObjectArgs.builder()
                             .bucket(object[0])
                             .object(filePath)
                             .build());
             FileOutputStream outputStream = new FileOutputStream(new File(fileSavePath))) {
            inputStream.transferTo(outputStream);
            return "下载成功:" + fileSavePath;
        } catch (Exception e) {
            log.error("minio down file error. pathUrl:{}", pathUrl, e);
            throw new RuntimeException("下载文件失败", e);
        }
    }

    private InputStream limited(InputStream inputStream) {
        return new LimitedUploadStream(inputStream, filePolicy.getMaxBytes());
    }

    /** 解析上传返回的 URL，同时接受 endpoint 与 read-path 前缀。 */
    private String[] parseObject(String pathUrl) {
        if (pathUrl == null || pathUrl.isBlank()) {
            throw new IllegalArgumentException("MinIO pathUrl must not be blank");
        }
        String key = pathUrl;
        for (String prefix : new String[]{minIOConfigProperties.getReadPath(), minIOConfigProperties.getEndpoint()}) {
            if (prefix == null || prefix.isBlank()) {
                continue;
            }
            String normalized = prefix.endsWith("/") ? prefix.substring(0, prefix.length() - 1) : prefix;
            if (pathUrl.startsWith(normalized + "/")) {
                key = pathUrl.substring(normalized.length() + 1);
                break;
            }
        }
        int index = key.indexOf(separator);
        if (index <= 0 || index == key.length() - 1) {
            throw new IllegalArgumentException("Invalid MinIO pathUrl: " + pathUrl);
        }
        return new String[]{key.substring(0, index), key.substring(index + 1)};
    }

    private static final class LimitedUploadStream extends java.io.FilterInputStream {
        private final long maxBytes;
        private long read;

        private LimitedUploadStream(InputStream in, long maxBytes) {
            super(in);
            this.maxBytes = maxBytes;
        }

        @Override
        public int read() throws IOException {
            int value = super.read();
            if (value >= 0) {
                count(1);
            }
            return value;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            int n = super.read(b, off, len);
            if (n > 0) {
                count(n);
            }
            return n;
        }

        private void count(int n) throws IOException {
            read += n;
            if (maxBytes > 0 && read > maxBytes) {
                throw new IOException("file too large");
            }
        }
    }

    /** 首次上传时自动创建默认桶，避免本地 MinIO 还没手工建桶。 */
    private void ensureBucket() throws Exception {
        String bucket = minIOConfigProperties.getBucket();
        boolean exists = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
        if (!exists) {
            minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
        }
        // 默认私有桶；即使旧环境曾经打开匿名下载，也在启动后的首次访问时关掉。
        minioClient.deleteBucketPolicy(DeleteBucketPolicyArgs.builder().bucket(bucket).build());
    }
}
