package com.instancescale.common.whitelist;

/**
 * 网关白名单在 Redis 中的键名。
 * <p>用户端 {@code gateway:white-list}，管理端 {@code admin:gateway:white-list}。
 * 前缀非空时拼在键前；前缀为空则只用后缀。工具类，不可实例化。</p>
 */
public final class WhitelistRedisKeys {

    public static final String GATEWAY_KEY = "gateway:white-list";
    public static final String ADMIN_GATEWAY_KEY = "admin:gateway:white-list";

    private WhitelistRedisKeys() {}

    public static String userWhitelistHashKey(String keyPrefix) {
        return buildKey(keyPrefix, GATEWAY_KEY);
    }

    public static String adminWhitelistHashKey(String keyPrefix) {
        return buildKey(keyPrefix, ADMIN_GATEWAY_KEY);
    }

    private static String buildKey(String keyPrefix, String keySuffix) {
        if (keyPrefix == null || keyPrefix.trim().isEmpty()) {
            return keySuffix;
        }
        return keyPrefix.trim() + ":" + keySuffix;
    }
}
