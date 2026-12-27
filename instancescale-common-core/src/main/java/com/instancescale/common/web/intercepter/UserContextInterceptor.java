package com.instancescale.common.web.intercepter;

import com.instancescale.common.context.UserContext;
import com.instancescale.common.web.GatewayTokenHeaders;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/**
 * 用户上下文拦截器，负责从 HTTP 请求头中解析用户信息并绑定到当前线程。
 *
 * <p>该拦截器在请求预处理阶段（preHandle）从请求头中提取用户编号、昵称、手机号、
 * 邮箱、语言偏好和令牌ID等信息，构建 {@link UserContext} 对象并设置到当前线程的
 * {@link InheritableThreadLocal} 中，供后续业务代码使用。</p>
 *
 * <p>在请求完成后（afterCompletion）自动清理上下文，防止线程池复用时的上下文污染。</p>
 *
 * <p>配置说明：</p>
 * <ul>
 *     <li>通常在 {@link com.instancescale.common.config.ContextConfig} 中注册</li>
 *     <li>拦截所有路径的请求（/**）</li>
 * </ul>
 *
 * <p><b>请求头映射关系：</b></p>
 * <table border="1">
 *     <tr><th>请求头名称</th><th>UserContext 字段</th><th>是否需要解码</th></tr>
 *     <tr><td>userNo</td><td>userNo</td><td>否</td></tr>
 *     <tr><td>userNickname</td><td>nickname</td><td>是</td></tr>
 *     <tr><td>userPhone</td><td>phone</td><td>否</td></tr>
 *     <tr><td>userEmail</td><td>email</td><td>否</td></tr>
 *     <tr><td>Accept-Language</td><td>languageCode</td><td>是</td></tr>
 *     <tr><td>token_id</td><td>tokenId</td><td>是</td></tr>
 * </table>
 *
 * <p><b>安全注意事项：</b></p>
 * <ul>
 *     <li>只有 {@code instancescale.security.bind-user-no-header=true} 时才读取明文身份头</li>
 *     <li>打开绑定后，配置了 {@code instancescale.security.gateway-token} 时，非空 {@code userNo} 必须携带匹配的 {@code X-InstanceScale-Gateway-Token}（兼容 {@code X-Sy-Gateway-Token}），否则 401 且不绑定上下文</li>
 *     <li>仅配置网关令牌不会重新信任 {@code userNo}；{@code userNo} 为空的公开请求直接放行</li>
 *     <li>昵称和令牌ID等字段可能包含特殊字符，需要 URL 解码</li>
 * </ul>
 *
 * <p><b>线程安全：</b>本拦截器利用 {@link UserContext} 的 ThreadLocal 机制，
 * 每个请求线程拥有独立的上下文实例，线程之间互不干扰。</p>
 *
 * @author InstanceScale
 * @see com.instancescale.common.context.UserContext
 * @see com.instancescale.common.config.ContextConfig
 */
public class UserContextInterceptor implements HandlerInterceptor {

    static final String GATEWAY_TOKEN_HEADER = GatewayTokenHeaders.HEADER;

    /** Blank means dev mode: bind userNo without a gateway token. */
    private final String gatewayToken;

    /**
     * When false, ignore the unsigned {@code userNo} header even if a gateway token is configured.
     * Login-token interceptors can still populate {@link UserContext}.
     */
    private final boolean bindUserNoHeader;

    /** 默认构造函数（不校验网关令牌） */
    public UserContextInterceptor() {
        this("", false);
    }

    /**
     * @param gatewayToken {@code instancescale.security.gateway-token}; blank disables the check
     */
    public UserContextInterceptor(String gatewayToken) {
        this(gatewayToken, false);
    }

    /**
     * @param gatewayToken     {@code instancescale.security.gateway-token}; blank disables the check
     * @param bindUserNoHeader whether to copy {@code userNo} from the request header
     */
    public UserContextInterceptor(String gatewayToken, boolean bindUserNoHeader) {
        this.gatewayToken = gatewayToken == null ? "" : gatewayToken.trim();
        this.bindUserNoHeader = bindUserNoHeader;
    }

    /**
     * 请求预处理方法，在控制器方法执行前调用。
     *
     * <p>从请求头中提取用户信息，构建用户上下文并绑定到当前线程。
     * 此方法是拦截器的核心逻辑，负责将网关传递的用户信息解析为 {@link UserContext} 对象。</p>
     *
     * <p><b>执行流程：</b></p>
     * <ol>
     *     <li>从 HTTP 请求头中逐个提取用户信息字段</li>
     *     <li>对可能包含中文等特殊字符的字段进行 URL 解码</li>
     *     <li>构建 {@link UserContext} 对象并设置到当前线程</li>
     *     <li>返回 true 继续执行后续拦截器和控制器方法</li>
     * </ol>
     *
     * <p><b>注意事项：</b></p>
     * <ul>
     *     <li>即使部分请求头缺失，也会创建 UserContext 对象（可能字段为 null）</li>
     *     <li>解析失败不会中断请求处理，仅记录日志</li>
     * </ul>
     *
     * @param request  HTTP 请求对象
     * @param response HTTP 响应对象
     * @param handler  处理器对象（通常是控制器方法）
     * @return true 继续后续处理；已配置网关令牌但 {@code userNo} 与网关令牌头不匹配时返回 false（401，不绑定上下文）
     * @throws Exception 处理过程中可能抛出的异常
     */
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 只在显式打开 bind-user-no-header 时读取明文身份头。网关令牌只负责校验，不负责重新打开信任。
        boolean trustIdentityHeaders = this.bindUserNoHeader;
        String userNo = trustIdentityHeaders ? request.getHeader("userNo") : null;
        // 打开绑定后，非空 userNo 必须来自持有共享令牌的网关（或带同一令牌的 Feign）。令牌未配置时保持原行为。
        if (StringUtils.isNotBlank(this.gatewayToken) && StringUtils.isNotBlank(userNo)
                && !GatewayTokenHeaders.matches(request, this.gatewayToken)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return false;
        }
        // 昵称需要 URL 解码，因为可能包含中文等特殊字符
        String userNickname = trustIdentityHeaders ? this.decodeHeader(request.getHeader("userNickname")) : null;
        String userPhone = trustIdentityHeaders ? request.getHeader("userPhone") : null;
        String userEmail = trustIdentityHeaders ? request.getHeader("userEmail") : null;
        // 语言偏好从 Accept-Language 请求头获取
        String language = this.decodeHeader(request.getHeader("Accept-Language"));
        // 令牌ID需要 URL 解码。登录令牌模式由 LoginTokenInterceptor 解析，避免伪造 token_id。
        String tokenId = trustIdentityHeaders ? this.decodeHeader(request.getHeader("token_id")) : null;

        // 构建用户上下文对象
        UserContext userContext = new UserContext();
        userContext.setUserNo(userNo);
        userContext.setNickname(userNickname);
        userContext.setPhone(userPhone);
        userContext.setEmail(userEmail);
        userContext.setLanguageCode(language);
        userContext.setTokenId(tokenId);

        // 将用户上下文绑定到当前线程，后续业务代码可通过 UserContext.get() 获取
        UserContext.set(userContext);

        // 返回 true 继续执行后续处理
        return HandlerInterceptor.super.preHandle(request, response, handler);
    }

    /**
     * 对请求头值进行 URL 解码。
     *
     * <p>当请求头值包含中文、空格等特殊字符时，网关或代理可能会对其进行 URL 编码，
     * 此方法将其解码为原始值。使用 UTF-8 字符集进行解码。</p>
     *
     * <p><b>容错处理：</b>如果解码失败（如格式错误的编码序列），
     * 方法不会抛出异常，而是返回原始值，确保服务可用性。</p>
     *
     * <p><b>安全考虑：</b>URL 解码可能引入特殊字符（如换行符、空字节等），
     * 使用此方法解码后的值应被视为不可信输入，必要时应进行额外的清理。</p>
     *
     * @param headerValue 请求头原始值
     * @return 解码后的值，若为空则直接返回，若解码失败则返回原始值
     */
    private String decodeHeader(String headerValue) {
        if (StringUtils.isBlank(headerValue)) {
            return headerValue;
        } else {
            try {
                return URLDecoder.decode(headerValue, StandardCharsets.UTF_8);
            } catch (Exception var3) {
                // 解码失败时返回原始值，避免因编码问题导致服务不可用
                return headerValue;
            }
        }
    }

    /**
     * 请求完成后回调，清理当前线程的用户上下文。
     *
     * <p>无论请求成功还是异常，都会执行此方法清理资源，
     * 确保线程池复用时不会残留上次请求的用户上下文。</p>
     *
     * <p><b>清理必要性：</b></p>
     * <ul>
     *     <li>防止内存泄漏：InheritableThreadLocal 在线程池场景下不会自动清理</li>
     *     <li>防止上下文污染：线程复用时，新请求可能读取到旧的上下文</li>
     *     <li>防止越权访问：如果上下文残留，可能导致用户访问到其他用户的资源</li>
     * </ul>
     *
     * <p><b>调用保证：</b>无论 preHandle 返回 true 还是 false，
     * 无论控制器方法是否抛出异常，此方法都会被调用。</p>
     *
     * @param request  HTTP 请求对象
     * @param response HTTP 响应对象
     * @param handler  处理器对象
     * @param ex       处理过程中产生的异常，无异常时为 null
     */
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.cleanUp();
    }
}
