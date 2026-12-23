/**
 * 文件存储自动装配与上传策略。
 * <p>
 * 配置了 MinIO {@code endpoint} 时走对象存储；否则 {@code LocalFileStorageAutoConfiguration} 提供本地磁盘兜底。
 * {@code FilePolicy} 校验扩展名与 MIME 白名单，并拒绝 {@code ..} 和路径分隔符。
 * 见仓库根 {@code CAPABILITY.md}。
 */
package com.instancescale.file.config;
