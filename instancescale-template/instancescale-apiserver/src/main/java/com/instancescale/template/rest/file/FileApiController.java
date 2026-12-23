package com.instancescale.template.rest.file;

import com.instancescale.common.annotation.RequireUserLogin;
import com.instancescale.common.context.UserContext;
import com.instancescale.file.config.FilePolicyProperties;
import com.instancescale.file.config.MinIOConfigProperties;
import com.instancescale.file.service.FileStorageService;
import com.instancescale.model.api.response.ApiResult;
import com.instancescale.model.errorcode.BaseErrorCode;
import com.instancescale.model.exception.InstanceScaleException;
import com.instancescale.ratelimit.annotation.RateLimit;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * 模板文件上传与下载。登录后写入对象存储，下载只允许上传者取回。
 */
@Tag(name = "文件")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/file")
public class FileApiController {

    private final FileStorageService fileStorageService;
    private final FilePolicyProperties filePolicyProperties;
    private final FileOwnershipService fileOwnershipService;
    private final MinIOConfigProperties minIOConfigProperties;

    public FileApiController(FileStorageService fileStorageService,
                             FilePolicyProperties filePolicyProperties,
                             FileOwnershipService fileOwnershipService,
                             ObjectProvider<MinIOConfigProperties> minIOConfigProperties) {
        this.fileStorageService = fileStorageService;
        this.filePolicyProperties = filePolicyProperties;
        this.fileOwnershipService = fileOwnershipService;
        this.minIOConfigProperties = minIOConfigProperties.getIfAvailable();
    }

    @Operation(summary = "上传文件")
    @RequireUserLogin
    @RateLimit(key = "'upload:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 20, windowSeconds = 60, message = "上传过于频繁，请稍后再试")
    @PostMapping("/upload")
    public ApiResult<Map<String, String>> upload(@RequestParam("file") MultipartFile file) throws IOException {
        if (file == null || file.isEmpty() || !StringUtils.hasText(file.getOriginalFilename())) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "文件不能为空");
        }
        if (filePolicyProperties.getMaxBytes() > 0 && file.getSize() > filePolicyProperties.getMaxBytes()) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "文件过大");
        }
        try {
            String declaredType = com.instancescale.file.config.FilePolicy.effectiveContentType(
                    file.getOriginalFilename(), file.getContentType());
            String url = fileStorageService.uploadCustomFile(
                    "template", file.getOriginalFilename(), declaredType, file.getInputStream());
            fileOwnershipService.remember(url, currentUserNo());
            return ApiResult.success(Map.of("url", url));
        } catch (IllegalArgumentException ex) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, ex.getMessage());
        }
    }

    @Operation(summary = "下载文件")
    @RequireUserLogin
    @RateLimit(key = "'download:' + T(com.instancescale.common.context.UserContext).get().userNo", limit = 40, windowSeconds = 60, message = "下载过于频繁，请稍后再试")
    @GetMapping("/download")
    public ResponseEntity<InputStreamResource> download(@RequestParam("url") String url) throws IOException {
        if (!allowedUrl(url)) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "文件地址不合法");
        }
        if (!fileOwnershipService.ownedBy(url, currentUserNo())) {
            throw new InstanceScaleException(BaseErrorCode.RESOURCE_NOT_FOUND, "文件不存在或无权访问");
        }
        Path temp = Files.createTempFile("instancescale-", ".bin");
        try {
            fileStorageService.downLoadFile(url, temp.toString());
            InputStream inputStream = new FilterInputStream(Files.newInputStream(temp)) {
                @Override
                public void close() throws IOException {
                    try {
                        super.close();
                    } finally {
                        Files.deleteIfExists(temp);
                    }
                }
            };
            String filename = filenameOf(url);
            String encoded = java.net.URLEncoder.encode(filename, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"; filename*=UTF-8''" + encoded)
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .contentLength(Files.size(temp))
                    .body(new InputStreamResource(inputStream));
        } catch (RuntimeException | IOException ex) {
            Files.deleteIfExists(temp);
            throw new InstanceScaleException(BaseErrorCode.FILE_OP_ERROR, "文件下载失败");
        }
    }

    private boolean allowedUrl(String url) {
        if (!StringUtils.hasText(url) || url.contains("..")) {
            return false;
        }
        if (url.startsWith("local://") && url.contains("/template/")) {
            return true;
        }
        if (minIOConfigProperties == null || !StringUtils.hasText(minIOConfigProperties.getReadPath())) {
            return false;
        }
        String prefix = minIOConfigProperties.getReadPath();
        if (prefix.endsWith("/")) {
            prefix = prefix.substring(0, prefix.length() - 1);
        }
        return url.startsWith(prefix + "/") && url.contains("/template/");
    }

    private static String filenameOf(String url) {
        int slash = url.lastIndexOf('/');
        String name = slash >= 0 ? url.substring(slash + 1) : "download.bin";
        return name.replace("\"", "");
    }

    private static String currentUserNo() {
        UserContext context = UserContext.get();
        if (context == null || !StringUtils.hasText(context.getUserNo())) {
            throw new InstanceScaleException(BaseErrorCode.USER_NOT_LOGIN);
        }
        return context.getUserNo();
    }
}
