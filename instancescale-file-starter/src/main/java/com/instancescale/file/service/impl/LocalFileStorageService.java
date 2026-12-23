package com.instancescale.file.service.impl;

import com.instancescale.file.config.FilePolicy;
import com.instancescale.file.config.FilePolicyProperties;
import com.instancescale.file.service.FileStorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * 本地磁盘存储：无 MinIO 时的默认实现，保证本地开箱即可上传文件。
 * <p>返回路径形如 {@code local://{prefix}/{yyyy/MM/dd}/{filename}}，不暴露磁盘绝对路径。</p>
 */
public class LocalFileStorageService implements FileStorageService {

    private static final Logger log = LoggerFactory.getLogger(LocalFileStorageService.class);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy/MM/dd");
    private static final String LOCAL_SCHEME = "local://";

    private final Path baseDir;
    private final FilePolicyProperties policy;

    public LocalFileStorageService(Path baseDir, FilePolicyProperties policy) {
        this.baseDir = baseDir.toAbsolutePath().normalize();
        this.policy = policy == null ? new FilePolicyProperties() : policy;
    }

    public LocalFileStorageService(Path baseDir) {
        this(baseDir, new FilePolicyProperties());
    }

    @Override
    public String uploadImgFile(String prefix, String filename, InputStream inputStream) {
        return store(prefix, filename, inputStream);
    }

    @Override
    public String uploadHtmlFile(String prefix, String filename, InputStream inputStream) {
        return store(prefix, filename, inputStream);
    }

    @Override
    public String uploadFile(String prefix, String filename, InputStream inputStream) {
        return store(prefix, filename, inputStream);
    }

    @Override
    public String uploadCustomFile(String prefix, String filename, String fileType, InputStream inputStream) {
        FilePolicy.assertAllowed(policy, filename, fileType);
        return store(prefix, filename, inputStream);
    }

    @Override
    public void delete(String pathUrl) {
        Path path = resolve(pathUrl);
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("[LocalFileStorage] delete failed {}: {}", path, e.getMessage());
        }
    }

    @Override
    public String downLoadFile(String pathUrl, String fileSavePath) {
        Path src = resolve(pathUrl);
        if (src == null) {
            throw new IllegalArgumentException("unsupported path: " + pathUrl);
        }
        Path dst = Path.of(fileSavePath);
        try {
            Files.createDirectories(dst.getParent());
            Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING);
            return dst.toAbsolutePath().toString();
        } catch (IOException e) {
            throw new IllegalStateException("download failed", e);
        }
    }

    private String store(String prefix, String filename, InputStream inputStream) {
        FilePolicy.assertAllowed(policy, filename, FilePolicy.resolveContentType(filename));
        String stored = FilePolicy.storedFilename(filename);
        String safePrefix = prefix == null || prefix.isBlank() ? "misc" : prefix.replace('\\', '/').replace("..", "");
            Path dir = baseDir.resolve(safePrefix)
                    .resolve(LocalDate.now(java.time.ZoneOffset.UTC).format(DAY)).normalize();
        if (!dir.startsWith(baseDir)) {
            throw new IllegalArgumentException("path escapes baseDir");
        }
        try {
            Files.createDirectories(dir);
            Path target = dir.resolve(stored).normalize();
            if (!target.startsWith(baseDir)) {
                throw new IllegalArgumentException("path escapes baseDir");
            }
            long copied = Files.copy(new LimitedInputStream(inputStream, policy.getMaxBytes()), target,
                    StandardCopyOption.REPLACE_EXISTING);
            FilePolicy.assertSize(policy, copied);
            return LOCAL_SCHEME + baseDir.relativize(target).toString().replace('\\', '/');
        } catch (IOException e) {
            throw new IllegalStateException("local upload failed", e);
        }
    }

    private Path resolve(String pathUrl) {
        if (pathUrl == null || pathUrl.isBlank()) {
            return null;
        }
        String relative;
        if (pathUrl.startsWith(LOCAL_SCHEME)) {
            relative = pathUrl.substring(LOCAL_SCHEME.length());
        } else if (pathUrl.startsWith("file://")) {
            Path legacy = Path.of(pathUrl.substring("file://".length())).toAbsolutePath().normalize();
            return legacy.startsWith(baseDir) ? legacy : null;
        } else {
            return null;
        }
        if (relative.contains("..")) {
            throw new IllegalArgumentException("illegal local path");
        }
        Path resolved = baseDir.resolve(relative).normalize();
        if (!resolved.startsWith(baseDir)) {
            throw new IllegalArgumentException("path escapes baseDir");
        }
        return resolved;
    }

    private static final class LimitedInputStream extends InputStream {
        private final InputStream delegate;
        private final long maxBytes;
        private long read;

        private LimitedInputStream(InputStream delegate, long maxBytes) {
            this.delegate = delegate;
            this.maxBytes = maxBytes;
        }

        @Override
        public int read() throws IOException {
            int value = delegate.read();
            if (value >= 0) {
                count(1);
            }
            return value;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            int n = delegate.read(b, off, len);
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

        @Override
        public void close() throws IOException {
            delegate.close();
        }
    }
}
