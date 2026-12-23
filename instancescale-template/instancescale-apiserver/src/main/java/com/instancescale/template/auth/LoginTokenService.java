package com.instancescale.template.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Set;
import java.util.HexFormat;
import java.util.UUID;

/**
 * 模板登录令牌。Redis 只保存令牌哈希，多实例共享，过期自动失效。
 * 同一用户最多保留 {@code max-sessions} 个有效会话，超出时淘汰最早签发的令牌。
 */
@Service
public class LoginTokenService {

    static final String KEY_PREFIX = "login:token:";

    private final StringRedisTemplate redisTemplate;
    private final Duration ttl;
    private final int maxSessions;

    public LoginTokenService(StringRedisTemplate redisTemplate,
                             @Value("${instancescale.template.login.ttl-hours:168}") long ttlHours,
                             @Value("${instancescale.template.login.max-sessions:5}") int maxSessions) {
        this.redisTemplate = redisTemplate;
        this.ttl = Duration.ofHours(Math.max(ttlHours, 1));
        this.maxSessions = Math.max(maxSessions, 1);
    }

    public String issue(String userNo) {
        String token = UUID.randomUUID().toString().replace("-", "");
        String hash = sha256(token);
        redisTemplate.opsForValue().set(KEY_PREFIX + hash, userNo, ttl);
        String userKey = userTokensKey(userNo);
        migrateLegacySet(userKey);
        redisTemplate.opsForZSet().add(userKey, hash, System.currentTimeMillis());
        redisTemplate.expire(userKey, ttl);
        trimSessions(userKey);
        return token;
    }

    public String resolve(String token) {
        if (!StringUtils.hasText(token)) {
            return null;
        }
        return redisTemplate.opsForValue().get(tokenKey(token.trim()));
    }

    public void revoke(String token) {
        if (!StringUtils.hasText(token)) {
            return;
        }
        String trimmed = token.trim();
        String hash = sha256(trimmed);
        String userNo = redisTemplate.opsForValue().get(KEY_PREFIX + hash);
        redisTemplate.delete(KEY_PREFIX + hash);
        if (StringUtils.hasText(userNo)) {
            String userKey = userTokensKey(userNo);
            if (org.springframework.data.redis.connection.DataType.ZSET.equals(redisTemplate.type(userKey))) {
                redisTemplate.opsForZSet().remove(userKey, hash);
            } else {
                redisTemplate.opsForSet().remove(userKey, hash);
            }
        }
    }

    /** 删除用户或改密后吊销该用户全部登录令牌。 */
    public void revokeAll(String userNo) {
        if (!StringUtils.hasText(userNo)) {
            return;
        }
        String userKey = userTokensKey(userNo);
        Set<String> hashes = redisTemplate.opsForZSet().range(userKey, 0, -1);
        if (hashes != null) {
            for (String tokenHash : hashes) {
                if (StringUtils.hasText(tokenHash)) {
                    redisTemplate.delete(KEY_PREFIX + tokenHash);
                }
            }
        }
        if (org.springframework.data.redis.connection.DataType.SET.equals(redisTemplate.type(userKey))) {
            Set<String> legacy = redisTemplate.opsForSet().members(userKey);
            if (legacy != null) {
                for (String tokenHash : legacy) {
                    if (StringUtils.hasText(tokenHash)) {
                        redisTemplate.delete(KEY_PREFIX + tokenHash);
                    }
                }
            }
        }
        redisTemplate.delete(userKey);
    }

    static String tokenKey(String token) {
        return KEY_PREFIX + sha256(token);
    }

    private void trimSessions(String userKey) {
        Long size = redisTemplate.opsForZSet().zCard(userKey);
        if (size == null || size <= maxSessions) {
            return;
        }
        Set<String> stale = redisTemplate.opsForZSet().range(userKey, 0, size - maxSessions - 1);
        if (stale == null) {
            return;
        }
        for (String tokenHash : stale) {
            redisTemplate.delete(KEY_PREFIX + tokenHash);
            redisTemplate.opsForZSet().remove(userKey, tokenHash);
        }
    }

    private void migrateLegacySet(String userKey) {
        if (!org.springframework.data.redis.connection.DataType.SET.equals(redisTemplate.type(userKey))) {
            return;
        }
        Set<String> legacy = redisTemplate.opsForSet().members(userKey);
        redisTemplate.delete(userKey);
        if (legacy == null || legacy.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        for (String tokenHash : legacy) {
            if (StringUtils.hasText(tokenHash)) {
                redisTemplate.opsForZSet().add(userKey, tokenHash, now);
            }
        }
    }

    private static String userTokensKey(String userNo) {
        return "login:user:" + userNo;
    }

    private static String sha256(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    public long expireSeconds() {
        return ttl.toSeconds();
    }
}
