# instancescale-file-starter

文件上传、下载与删除。配置了 `instancescale.file.minio.endpoint` 时走 MinIO，否则落到本地目录 `instancescale.file.local.base-dir`（默认 `./data/media`）。

坐标：`io.instancescale:instancescale-file-starter:1.0-SNAPSHOT`。首次上传会自动创建配置的桶。

## 配置

```yaml
instancescale:
  file:
    minio:
      endpoint: http://127.0.0.1:9000
      access-key: ${MINIO_ACCESS_KEY:instancescale}
      secret-key: ${MINIO_SECRET_KEY:instancescale}
      bucket: instancescale
      read-path: http://127.0.0.1:9000
    policy:
      allowed-content-types: [image/jpeg, image/png, image/webp, video/mp4, video/webm, text/plain]
      max-bytes: 5242880
```

本地 Compose：

```bash
docker compose --profile deps up -d
```

会启动 MinIO 兼容对象存储 `9000` / 控制台 `9001`，并创建桶 `instancescale`。镜像是 `pgsty/silo`。桶默认私有，匿名下载关闭。

## 用法

注入 `FileStorageService`：

```java
String url = fileStorageService.uploadFile("avatar", file.getOriginalFilename(), file.getInputStream());
```

上传对象名会加随机前缀，避免同名覆盖。声明的 Content-Type 必须和扩展名一致；`application/octet-stream` 按扩展名判定。本地兜底返回 `local://` 相对路径，不暴露磁盘绝对路径。目录按 UTC 日期划分。

模板示例：登录后 `POST /api/file/upload`，下载用 `GET /api/file/download?url=`。
