package com.instancescale.template.rest.file;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;

/**
 * 上传文件归属。下载时只允许上传者取回，避免凭 URL 越权读取。
 */
@Service
public class FileOwnershipService {

    private static final String PREFIX = "file:owner:";
    private static final Duration TTL = Duration.ofDays(30);

    private final StringRedisTemplate redisTemplate;

    public FileOwnershipService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void remember(String url, String userNo) {
        if (!StringUtils.hasText(url) || !StringUtils.hasText(userNo)) {
            return;
        }
        redisTemplate.opsForValue().set(PREFIX + sha256(url), userNo, TTL);
    }

    public boolean ownedBy(String url, String userNo) {
        if (!StringUtils.hasText(url) || !StringUtils.hasText(userNo)) {
            return false;
        }
        String key = PREFIX + sha256(url);
        String owner = redisTemplate.opsForValue().get(key);
        if (!userNo.equals(owner)) {
            return false;
        }
        redisTemplate.expire(key, TTL);
        return true;
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
