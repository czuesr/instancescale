package com.instancescale.file.config;

import com.instancescale.file.constant.FileNameConstant;

/**
 * 上传策略校验：扩展名/MIME 白名单 + 文件名路径穿越防护。
 */
public final class FilePolicy {

    private FilePolicy() {
    }

    public static void assertSafeFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("filename required");
        }
        if (filename.contains("..") || filename.contains("/") || filename.contains("\\")) {
            throw new IllegalArgumentException("illegal filename: " + filename);
        }
    }

    public static String resolveContentType(String filename) {
        assertSafeFilename(filename);
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            throw new IllegalArgumentException("filename needs extension: " + filename);
        }
        String ext = filename.substring(dot + 1).toLowerCase();
        String mime = FileNameConstant.MIME_TYPES.get(ext);
        if (mime == null) {
            throw new IllegalArgumentException("unsupported extension: " + ext);
        }
        // 规范化 image/jpg → image/jpeg（常量表已是 jpeg）
        return normalizeMime(mime);
    }

    /** 存储对象名加上随机前缀，避免同一天同名文件互相覆盖。 */
    public static String storedFilename(String filename) {
        assertSafeFilename(filename);
        return java.util.UUID.randomUUID().toString().replace("-", "") + "-" + filename;
    }

    public static void assertSize(FilePolicyProperties policy, long size) {
        if (policy != null && policy.getMaxBytes() > 0 && size > policy.getMaxBytes()) {
            throw new IllegalArgumentException("file too large");
        }
    }

    /**
     * 浏览器或 curl 常把未知类型标成 {@code application/octet-stream}，这时按扩展名判定。
     * 其它显式类型必须和扩展名一致。
     */
    public static String effectiveContentType(String filename, String contentType) {
        String resolved = resolveContentType(filename);
        if (contentType == null || contentType.isBlank()) {
            return resolved;
        }
        String declared = normalizeMime(contentType);
        if ("application/octet-stream".equals(declared)) {
            return resolved;
        }
        return contentType;
    }

    public static void assertAllowed(FilePolicyProperties policy, String filename, String contentType) {
        String resolved = resolveContentType(filename);
        String declared = contentType == null ? "" : normalizeMime(contentType);
        if (!declared.isBlank()
                && !"application/octet-stream".equals(declared)
                && !resolved.equals(declared)) {
            throw new IllegalArgumentException("content-type does not match filename: " + filename);
        }
        if (policy.getAllowedContentTypes() == null || policy.getAllowedContentTypes().isEmpty()) {
            return;
        }
        boolean ok = policy.getAllowedContentTypes().stream()
                .map(FilePolicy::normalizeMime)
                .anyMatch(resolved::equals);
        if (!ok) {
            throw new IllegalArgumentException("content-type not allowed: " + resolved);
        }
    }

    public static void assertImage(String filename) {
        String mime = resolveContentType(filename);
        if (!mime.startsWith("image/")) {
            throw new IllegalArgumentException("filename is not an image: " + filename);
        }
    }

    public static void assertHtml(String filename) {
        String mime = resolveContentType(filename);
        if (!"text/html".equals(mime)) {
            throw new IllegalArgumentException("filename is not html: " + filename);
        }
    }

    static String normalizeMime(String mime) {
        if (mime == null || mime.isBlank()) {
            return "";
        }
        String normalized = mime.split(";")[0].trim().toLowerCase();
        return "image/jpg".equals(normalized) ? "image/jpeg" : normalized;
    }
}
