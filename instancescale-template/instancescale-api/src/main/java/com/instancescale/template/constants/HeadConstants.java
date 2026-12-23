package com.instancescale.template.constants;

/**
 * 请求头名称常量。
 * <p>只集中用户身份与租户头字段名，不读取请求、不校验取值。</p>
 */
public final class HeadConstants {
    private HeadConstants() {}
    public static final String HEADER_USER_NO = "userNo";
    public static final String HEADER_USER_NICKNAME = "userNickname";
    public static final String HEADER_USER_PHONE = "userPhone";
    public static final String HEADER_USER_EMAIL = "userEmail";
    public static final String HEADER_TOKEN_ID = "token_id";
    public static final String HEADER_TENANT_ID = "tenant-id";
}
