package com.instancescale.file.service;

import java.io.InputStream;

/**
 * 文件存储服务接口
 *
 * <p>定义文件上传、下载、删除等操作的标准接口。
 * 目前提供 MinIO 实现，后续可扩展 OSS、S3 等其他对象存储。</p>
 *
 * <p>所有上传方法返回文件的完整访问路径（URL），格式为：
 * {readPath}/{bucket}/{dirPath}/{yyyy/MM/dd}/{filename}</p>
 *
 * @author InstanceScale
 */
public interface FileStorageService {

    /**
     * 上传图片文件
     *
     * <p>按文件扩展名解析图片 Content-Type，并走上传白名单。</p>
     *
     * @param prefix      文件前缀（目录路径），如 "avatar"、"product"
     * @param filename    文件名（含扩展名），如 "photo.jpg"
     * @param inputStream 文件输入流
     * @return 文件完整访问路径
     */
    public String uploadImgFile(String prefix, String filename, InputStream inputStream);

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
    public String uploadHtmlFile(String prefix, String filename, InputStream inputStream);

    /**
     * 上传通用文件（自动识别文件类型）
     *
     * <p>根据文件扩展名自动匹配 MIME 类型。
     * 不支持的扩展名会抛出异常。</p>
     *
     * @param prefix      文件前缀（目录路径）
     * @param filename    文件名（含扩展名）
     * @param inputStream 文件输入流
     * @return 文件完整访问路径
     * @throws RuntimeException 不支持的文件类型时抛出
     */
    public String uploadFile(String prefix, String filename, InputStream inputStream);

    /**
     * 上传自定义 MIME 类型的文件
     *
     * <p>允许调用方指定 Content-Type，适用于特殊文件类型场景。</p>
     *
     * @param prefix      文件前缀（目录路径）
     * @param filename    文件名（含扩展名）
     * @param fileType    MIME 类型，如 "text/html"、"application/pdf"
     * @param inputStream 文件输入流
     * @return 文件完整访问路径
     */
    public String uploadCustomFile(String prefix, String filename, String fileType, InputStream inputStream);

    /**
     * 删除文件
     *
     * <p>根据完整路径 URL 解析出 bucket 和 object key，执行删除操作。</p>
     *
     * @param pathUrl 文件完整访问路径
     */
    public void delete(String pathUrl);

    /**
     * 下载文件到本地指定路径
     *
     * <p>从对象存储下载文件并保存到服务器本地文件系统。</p>
     *
     * @param pathUrl      文件完整访问路径
     * @param fileSavePath 本地保存路径
     * @return 下载结果描述
     * @throws RuntimeException 下载失败时抛出
     */
    public String downLoadFile(String pathUrl, String fileSavePath);
}
