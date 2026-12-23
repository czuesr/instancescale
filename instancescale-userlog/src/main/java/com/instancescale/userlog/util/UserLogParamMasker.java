package com.instancescale.userlog.util;

import java.util.regex.Pattern;

/**
 * 操作日志入参脱敏。密码、令牌和密钥字段在写入 MQ / 日志前替换为 {@code ***}。
 */
public final class UserLogParamMasker {

    private static final Pattern SENSITIVE = Pattern.compile(
            "(?i)(\"(?:password|oldPassword|newPassword|token|secret|authorization|accessToken|refreshToken)\"\\s*:\\s*\")(.*?)(\")");

    private UserLogParamMasker() {
    }

    public static String mask(String json) {
        if (json == null || json.isEmpty()) {
            return json;
        }
        return SENSITIVE.matcher(json).replaceAll("$1***$3");
    }
}
