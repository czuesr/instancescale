package com.instancescale.common.web;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 网关与下游服务之间的共享信任头。
 * <p>
 * 正式头名为 {@link #HEADER}。{@link #LEGACY_HEADER} 仅兼容仍发送旧头名的网关。
 * </p>
 */
public final class GatewayTokenHeaders {

    /** 框架标准网关令牌头 */
    public static final String HEADER = "X-InstanceScale-Gateway-Token";

    /** 历史头名，校验时仍接受 */
    public static final String LEGACY_HEADER = "X-Sy-Gateway-Token";

    private GatewayTokenHeaders() {
    }

    /**
     * 请求是否携带与配置值一致的网关令牌。
     *
     * @param request  HTTP 请求
     * @param expected 配置的共享令牌
     * @return 新头或历史头任一匹配则为 true
     */
    public static boolean matches(HttpServletRequest request, String expected) {
        if (request == null || expected == null) {
            return false;
        }
        return expected.equals(request.getHeader(HEADER))
                || expected.equals(request.getHeader(LEGACY_HEADER));
    }
}
