package com.instancescale.file.constant;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 文件名与 MIME 类型常量映射
 *
 * <p>提供文件扩展名到 IANA 标准 MIME 类型的映射关系。
 * 用于上传文件时自动识别 Content-Type，确保 MinIO 存储的文件具有正确的 MIME 类型。</p>
 *
 * <p>覆盖的文件类型分类：</p>
 * <ul>
 *   <li>图片类型 - jpg/png/gif/webp/svg/bmp/ico/tiff 等</li>
 *   <li>文档类型 - pdf/txt/csv/doc(x)/xls(x)/ppt(x) 等</li>
 *   <li>代码/文本文件 - html/css/js/json/xml 等（带字符集声明）</li>
 *   <li>压缩包/归档文件 - zip/rar/7z/tar/gz/bz2 等</li>
 *   <li>音频文件 - mp3/wav/ogg/flac/aac 等</li>
 *   <li>视频文件 - mp4/mov/avi/mkv/webm/flv 等</li>
 *   <li>字体文件 - woff/woff2/ttf/otf 等</li>
 *   <li>特殊类型 - yaml/torrent 等</li>
 * </ul>
 *
 * <p>使用方式：通过 MIME_TYPES 静态 Map 查找，如 FileNameConstant.MIME_TYPES.get("pdf")</p>
 */
public class FileNameConstant {

    /** 不可变的 MIME 类型映射表（线程安全） */
    public static final Map<String, String> MIME_TYPES;
    static {
        Map<String, String> map = new HashMap<>();

        // ==================== 图片类型 (IANA 标准) ====================
        map.put("jpg", "image/jpeg");
        map.put("jpeg", "image/jpeg");
        map.put("png", "image/png");
        map.put("gif", "image/gif");
        map.put("webp", "image/webp");
        map.put("svg", "image/svg+xml");
        map.put("bmp", "image/bmp");
        map.put("ico", "image/x-icon");
        map.put("tiff", "image/tiff");

        // ==================== 文档类型 (Microsoft + OpenDocument) ====================
        map.put("pdf", "application/pdf");
        map.put("txt", "text/plain; charset=utf-8");
        map.put("csv", "text/csv; charset=utf-8");
        map.put("doc", "application/msword");
        map.put("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        map.put("xls", "application/vnd.ms-excel");
        map.put("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        map.put("ppt", "application/vnd.ms-powerpoint");
        map.put("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation");
        map.put("odt", "application/vnd.oasis.opendocument.text");
        map.put("ods", "application/vnd.oasis.opendocument.spreadsheet");

        // ==================== 代码/文本文件 (带字符集声明) ====================
        map.put("html", "text/html; charset=utf-8");
        map.put("htm", "text/html; charset=utf-8");
        map.put("css", "text/css; charset=utf-8");
        map.put("js", "application/javascript");  // 推荐使用 application/javascript
        map.put("mjs", "application/javascript");
        map.put("json", "application/json");
        map.put("xml", "application/xml");
        map.put("php", "application/x-httpd-php");
        map.put("java", "text/x-java-source");
        map.put("sh", "application/x-sh");

        // ==================== 压缩包/归档文件 ====================
        map.put("zip", "application/zip");
        map.put("rar", "application/vnd.rar");
        map.put("7z", "application/x-7z-compressed");
        map.put("tar", "application/x-tar");
        map.put("gz", "application/gzip");
        map.put("bz2", "application/x-bzip2");

        // ==================== 音频 (RFC 标准) ====================
        map.put("mp3", "audio/mpeg");
        map.put("wav", "audio/wav");
        map.put("ogg", "audio/ogg");
        map.put("flac", "audio/flac");
        map.put("aac", "audio/aac");

        // ==================== 视频 (RFC 标准) ====================
        map.put("mp4", "video/mp4");
        map.put("mov", "video/quicktime");
        map.put("avi", "video/x-msvideo");
        map.put("mkv", "video/x-matroska");
        map.put("webm", "video/webm");
        map.put("flv", "video/x-flv");

        // ==================== 字体文件 ====================
        map.put("woff", "font/woff");
        map.put("woff2", "font/woff2");
        map.put("ttf", "font/ttf");
        map.put("otf", "font/otf");

        // ==================== 特殊类型 ====================
        map.put("yaml", "application/x-yaml");
        map.put("yml", "application/x-yaml");
        map.put("torrent", "application/x-bittorrent");

        // 包装为不可变 Map，防止运行时被修改
        MIME_TYPES = Collections.unmodifiableMap(map);
    }
}
