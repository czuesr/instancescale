/**
 * 文件存储端口。
 * <p>
 * {@code FileStorageService} 定义上传、下载和删除，返回可访问路径。
 * MinIO 与本地磁盘实现在 {@code com.instancescale.file.service.impl}，由 {@code config} 按条件注册其中之一。
 */
package com.instancescale.file.service;
