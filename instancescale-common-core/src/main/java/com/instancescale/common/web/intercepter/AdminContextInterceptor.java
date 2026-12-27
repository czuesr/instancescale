package com.instancescale.common.web.intercepter;

import com.instancescale.common.context.AdminContext;
import com.instancescale.common.web.GatewayTokenHeaders;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/**
 * 管理员上下文拦截器，负责从后台管理请求头中解析管理员信息并绑定到当前线程。
 *
 * <p>该拦截器与 {@link UserContextInterceptor} 功能类似，但针对后台管理场景，
 * 将解析的用户信息绑定到 {@link AdminContext} 而非 {@link UserContext}。</p>
 *
 * <p>通常仅拦截 /admin/** 路径下的请求，避免对普通用户请求造成不必要的影响。</p>
 *
 * <p>拦截器生命周期：</p>
 * <ol>
 *     <li>preHandle：解析请求头，构建管理员上下文并绑定到当前线程</li>
 *     <li>afterCompletion：清理当前线程的管理员上下文</li>
 * </ol>
 *
 * <p><b>与 UserContextInterceptor 的区别：</b></p>
 * <ul>
 *     <li>本拦截器仅拦截 /admin/** 路径，UserContextInterceptor 拦截所有路径</li>
 *     <li>本拦截器构建 {@link AdminContext}，UserContextInterceptor 构建 {@link UserContext}</li>
 *     <li>AdminContext 包含 employeeNumber 和 employeeName 字段，用于审计追踪</li>
 * </ul>
 *
 * <p><b>请求头映射关系：</b></p>
 * <table border="1">
 *     <tr><th>请求头名称</th><th>AdminContext 字段</th><th>是否需要解码</th></tr>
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
 *     <li>令牌为空且未打开绑定时，忽略未签名的 {@code userNo}</li>
 *     <li>管理员上下文包含更高权限，应严格控制 /admin/** 路径的访问</li>
 *     <li>管理员操作应记录完整的审计日志</li>
 * </ul>
 *
 * @author InstanceScale
 * @see com.instancescale.common.context.AdminContext
 * @see com.instancescale.common.config.ContextConfig
 * @see UserContextInterceptor
 */
public class AdminContextInterceptor implements HandlerInterceptor {

    static final String GATEWAY_TOKEN_HEADER = GatewayTokenHeaders.HEADER;

    /** Blank means the gateway-token check is skipped when header binding is on. */
    private final String gatewayToken;

    /**
     * When false, ignore unsigned identity headers even if the gateway token is blank.
     */
    private final boolean bindUserNoHeader;

    /** 默认构造函数：不信任明文身份头 */
    public AdminContextInterceptor() {
        this("", false);
    }

    /**
     * @param gatewayToken {@code instancescale.security.gateway-token}; blank disables the check
     */
    public AdminContextInterceptor(String gatewayToken) {
        this(gatewayToken, false);
    }

    /**
     * @param gatewayToken     {@code instancescale.security.gateway-token}; blank disables the check
     * @param bindUserNoHeader whether to copy {@code userNo} from the request header
     */
    public AdminContextInterceptor(String gatewayToken, boolean bindUserNoHeader) {
        this.gatewayToken = gatewayToken == null ? "" : gatewayToken.trim();
        this.bindUserNoHeader = bindUserNoHeader;
    }

    /**
     * 请求预处理方法，在控制器方法执行前调用。
     *
     * <p>从 HTTP 请求头中提取管理员信息，构建 {@link AdminContext} 并绑定到当前线程。
     * 此方法是拦截器的核心逻辑，负责将网关传递的管理员信息解析为上下文对象。</p>
     *
     * <p><b>执行流程：</b></p>
     * <ol>
     *     <li>从 HTTP 请求头中逐个提取管理员信息字段</li>
     *     <li>对可能包含中文等特殊字符的字段进行 URL 解码</li>
     *     <li>构建 {@link AdminContext} 对象并设置到当前线程</li>
     *     <li>返回 true 继续执行后续拦截器和控制器方法；网关令牌不匹配时返回 false（401，不绑定上下文）</li>
     * </ol>
     *
     * <p><b>注意事项：</b></p>
     * <ul>
     *     <li>即使部分请求头缺失，也会创建 AdminContext 对象（可能字段为 null）</li>
     *     <li>解析失败不会中断请求处理，仅记录日志</li>
     *     <li>employeeNumber 和 employeeName 字段未从请求头解析，可能需要额外的认证服务调用</li>
     * </ul>
     *
     * @param request  HTTP 请求对象
     * @param response HTTP 响应对象
     * @param handler  处理器对象（通常是控制器方法）
     * @return true 继续后续处理；已配置网关令牌但 {@code userNo} 与网关令牌头不匹配时返回 false（401，不绑定上下文）
     * @throws Exception 处理过程中可能抛出的异常
     */
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        boolean trustIdentityHeaders = this.bindUserNoHeader;
        String userNo = trustIdentityHeaders ? request.getHeader("userNo") : null;
        // 打开绑定后，非空 userNo 必须来自持有共享令牌的网关（或带同一令牌的 Feign）。令牌未配置时保持原行为。
        if (StringUtils.isNotBlank(this.gatewayToken) && StringUtils.isNotBlank(userNo)
                && !GatewayTokenHeaders.matches(request, this.gatewayToken)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return false;
        }
        String userNickname = trustIdentityHeaders ? this.decodeHeader(request.getHeader("userNickname")) : null;
        String userPhone = trustIdentityHeaders ? request.getHeader("userPhone") : null;
        String userEmail = trustIdentityHeaders ? request.getHeader("userEmail") : null;
        String language = this.decodeHeader(request.getHeader("Accept-Language"));
        String tokenId = trustIdentityHeaders ? this.decodeHeader(request.getHeader("token_id")) : null;

        AdminContext adminContext = new AdminContext();
        adminContext.setUserNo(userNo);
        adminContext.setNickname(userNickname);
        adminContext.setPhone(userPhone);
        adminContext.setEmail(userEmail);
        adminContext.setLanguageCode(language);
        adminContext.setTokenId(tokenId);

        AdminContext.set(adminContext);

        return HandlerInterceptor.super.preHandle(request, response, handler);
    }

    /**
     * 对请求头值进行 URL 解码。
     *
     * <p>处理请求头中可能存在的 URL 编码字符，如中文、空格等。
     * 使用 UTF-8 字符集进行解码。</p>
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
                return headerValue;
            }
        }
    }

    /**
     * 请求完成后回调，清理当前线程的管理员上下文。
     *
     * <p>必须执行此清理操作，否则在使用线程池的 Web 服务器中，
     * 复用的线程可能携带上一次请求的管理员上下文信息，导致安全问题。</p>
     *
     * <p><b>清理必要性：</b></p>
     * <ul>
     *     <li>防止内存泄漏：InheritableThreadLocal 在线程池场景下不会自动清理</li>
     *     <li>防止上下文污染：线程复用时，新请求可能读取到旧的管理员上下文</li>
     *     <li>防止权限提升：如果管理员上下文残留，普通用户请求可能被误认为管理员操作</li>
     *     <li>防止审计错误：如果上下文残留，审计日志可能记录错误的操作者</li>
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
        AdminContext.cleanUp();
    }
}
