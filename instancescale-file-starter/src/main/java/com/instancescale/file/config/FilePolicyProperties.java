package com.instancescale.file.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 上传安全策略：{@code instancescale.file.policy.*}。
 */
@Data
@ConfigurationProperties(prefix = "instancescale.file.policy")
public class FilePolicyProperties {

    /**
     * 允许的 Content-Type；默认面向短视频封面/媒体。
     * 空列表表示不校验（不推荐）。
     */
    private List<String> allowedContentTypes = new ArrayList<>(List.of(
            "image/jpeg",
            "image/png",
            "image/webp",
            "video/mp4",
            "video/webm",
            "text/plain"
    ));

    /** 单文件最大字节；0=不限制。默认 5MB，与模板 multipart 上限对齐。 */
    private long maxBytes = 5L * 1024 * 1024;
}
