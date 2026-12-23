package com.instancescale.template.crypto;

import com.instancescale.crypto.aes.AesUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HexFormat;

/**
 * 模板敏感字段：库存 AES 密文，查询走 HMAC。兼容历史明文和旧版 HMAC。
 */
@Component
public class SensitiveFieldCodec {

    private static final Logger log = LoggerFactory.getLogger(SensitiveFieldCodec.class);
    static final String DEMO_LOCAL_KEY = "gpH04CwivnR23vl817R3ZNnVerkgGk/SS2LLx86N4dY=";

    private final String key;

    public SensitiveFieldCodec(String key) {
        this(key, null);
    }

    @Autowired
    public SensitiveFieldCodec(
            @Value("${instancescale.template.field-key:" + DEMO_LOCAL_KEY + "}") String key,
            Environment environment) {
        boolean prod = environment != null && environment.acceptsProfiles(Profiles.of("prod"));
        boolean placeholder = !StringUtils.hasText(key) || key.startsWith("<");
        if (prod && (placeholder || DEMO_LOCAL_KEY.equals(key))) {
            throw new IllegalStateException(
                    "prod 环境必须通过 TEMPLATE_FIELD_KEY 设置独立的 32 字节 Base64 密钥（可用 openssl rand -base64 32 生成）");
        }
        this.key = placeholder ? DEMO_LOCAL_KEY : key;
        if (DEMO_LOCAL_KEY.equals(this.key)) {
            log.warn("模板敏感字段正在使用本地演示密钥，仅限本机开发；生产环境请设置 TEMPLATE_FIELD_KEY（openssl rand -base64 32）");
        }
    }

    public String encrypt(String plain) {
        if (!StringUtils.hasText(plain)) {
            return null;
        }
        return AesUtil.encrypt(plain.trim(), key);
    }

    public String decrypt(String stored) {
        if (!StringUtils.hasText(stored)) {
            return stored;
        }
        if (looksPlain(stored)) {
            return stored;
        }
        try {
            return AesUtil.decrypt(stored, key);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("sensitive field decrypt failed", ex);
        }
    }

    public String hash(String plain) {
        return hmac(plain, hmacKeyBytes());
    }

    /** 旧版把 Base64 密钥当 UTF-8 字符串做 HMAC，登录查询仍接受，便于迁移。 */
    public String legacyHash(String plain) {
        return hmac(plain, key.getBytes(StandardCharsets.UTF_8));
    }

    public boolean looksPlain(String value) {
        return value != null && (value.matches("^1\\d{10}$") || value.contains("@"));
    }

    private byte[] hmacKeyBytes() {
        try {
            byte[] decoded = Base64.getDecoder().decode(key);
            if (decoded.length >= 16) {
                return decoded;
            }
        } catch (IllegalArgumentException ignored) {
            // 非 Base64 密钥按原始字节使用
        }
        return key.getBytes(StandardCharsets.UTF_8);
    }

    private static String hmac(String plain, byte[] keyBytes) {
        if (!StringUtils.hasText(plain)) {
            return null;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(keyBytes, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(plain.trim().getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC unavailable", ex);
        }
    }
}
