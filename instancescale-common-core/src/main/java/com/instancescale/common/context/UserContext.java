package com.instancescale.common.context;

import lombok.*;

import java.io.Serializable;
import java.util.Set;

/**
 * 用户上下文类，用于在请求处理过程中存储和传递当前登录用户的信息。
 *
 * <p>该类使用 {@link InheritableThreadLocal} 实现线程级别的上下文存储，
 * 确保在同一线程（包括子线程）中可以方便地获取当前用户信息，
 * 避免在每个方法中显式传递用户参数。</p>
 *
 * <p>典型使用场景：</p>
 * <ul>
 *     <li>在拦截器中解析请求头并设置用户上下文</li>
 *     <li>在业务代码中通过 {@link #get()} 获取当前用户信息</li>
 *     <li>在请求结束时通过 {@link #cleanUp()} 清理上下文，防止内存泄漏</li>
 * </ul>
 *
 * <p>用户信息包括：用户编号、昵称、手机号、邮箱、语言偏好、权限集合以及令牌ID。</p>
 *
 * <p><b>线程安全说明：</b>本类通过 {@link InheritableThreadLocal} 保证每个线程拥有独立的上下文副本，
 * 线程之间互不干扰。但必须在请求结束时调用 {@link #cleanUp()} 释放资源，
 * 否则在线程池复用场景下会导致上下文残留和内存泄漏。</p>
 *
 * <p><b>安全注意事项：</b></p>
 * <ul>
 *     <li>上下文信息应由网关或认证拦截器统一设置，业务代码不应直接 {@link #set(UserContext)}</li>
 *     <li>令牌ID（tokenId）应妥善保管，不应在日志中完整输出</li>
 *     <li>权限集合（permissions）应从可信来源加载，不应接受外部传入</li>
 * </ul>
 *
 * @author InstanceScale
 * @see com.instancescale.common.web.intercepter.UserContextInterceptor
 * @see com.instancescale.common.aspect.RequireUserLoginAspect
 * @see com.instancescale.common.aspect.RequireFunctionPermissionAspect
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserContext implements Serializable {

    /** 序列化版本号，用于保证序列化和反序列化的兼容性 */
    private static final long serialVersionUID = 1L;

    /**
     * 使用 InheritableThreadLocal 存储用户上下文，支持子线程继承父线程的上下文。
     * <p>在异步场景下，子线程可以自动获取父线程设置的用户上下文信息。</p>
     *
     * <p><b>生命周期说明：</b></p>
     * <ul>
     *     <li>创建时机：每个请求到达时，由 {@link com.instancescale.common.web.intercepter.UserContextInterceptor#preHandle} 创建并绑定</li>
     *     <li>销毁时机：每个请求结束时，由 {@link com.instancescale.common.web.intercepter.UserContextInterceptor#afterCompletion} 调用 {@link #cleanUp()} 移除</li>
     *     <li>继承机制：子线程通过 {@link InheritableThreadLocal} 自动继承父线程的上下文</li>
     * </ul>
     *
     * <p><b>注意：</b>使用线程池时，若线程被复用且未清理上下文，可能导致用户信息串线。
     * 必须确保在 afterCompletion 中调用 cleanUp()。</p>
     */
    private static final InheritableThreadLocal<UserContext> THREAD_LOCAL = new InheritableThreadLocal();

    /**
     * 用户唯一编号（如员工号、用户ID等）。
     * <p>作为用户身份的核心标识，用于权限校验、审计日志等场景。
     * 在登录校验切面中，此字段非空即视为用户已登录。</p>
     */
    private String userNo;

    /**
     * 用户昵称，用于界面展示。
     * <p>从请求头 userNickname 解码获取，可能包含中文等特殊字符。</p>
     */
    private String nickname;

    /**
     * 用户手机号。
     * <p>从请求头 userPhone 获取，用于用户识别和联系。</p>
     */
    private String phone;

    /**
     * 用户邮箱地址。
     * <p>从请求头 userEmail 获取，用于通知和用户识别。</p>
     */
    private String email;

    /**
     * 语言代码（如 "zh-CN"、"en-US"），用于国际化。
     * <p>从请求头 Accept-Language 获取，业务代码可根据此字段返回对应语言的内容。</p>
     */
    private String languageCode;

    /**
     * 用户拥有的功能权限编码集合。
     * <p>由认证服务或网关在登录后注入，用于权限控制切面的校验。
     * 权限编码格式通常为 "模块:资源:操作"（如 "system:user:list"）。</p>
     *
     * @see com.instancescale.common.aspect.RequireFunctionPermissionAspect
     */
    private Set<String> permissions;

    /**
     * 令牌ID，用于标识当前会话或登录凭证。
     * <p>从请求头 token_id 解码获取，用于会话管理和令牌注销等安全场景。</p>
     *
     * <p><b>安全提示：</b>此字段包含敏感信息，不应在日志中完整输出。</p>
     */
    private String tokenId;

    /**
     * 获取当前线程的用户上下文。
     *
     * <p>该方法从 {@link InheritableThreadLocal} 中获取当前线程绑定的用户上下文对象。
     * 在同一线程中多次调用返回相同的上下文实例。</p>
     *
     * <p><b>使用场景：</b></p>
     * <ul>
     *     <li>在 Controller 方法中获取当前登录用户信息</li>
     *     <li>在 Service 层进行业务逻辑处理时获取用户身份</li>
     *     <li>在 DAO 层进行数据隔离时获取用户编号</li>
     * </ul>
     *
     * <p><b>注意：</b>在请求拦截器设置上下文之前调用此方法会返回 null，
     * 业务代码应确保在使用前已通过拦截器或手动设置上下文。</p>
     *
     * @return 当前线程绑定的 {@link UserContext}，若未设置则返回 null
     * @see com.instancescale.common.web.intercepter.UserContextInterceptor#preHandle
     */
    public static UserContext get() {
        return (UserContext) THREAD_LOCAL.get();
    }

    /**
     * 设置当前线程的用户上下文。
     *
     * <p>通常由拦截器在请求预处理阶段调用，业务代码不应直接调用此方法。
     * 直接设置上下文可能绕过安全校验，存在安全风险。</p>
     *
     * <p><b>安全注意事项：</b></p>
     * <ul>
     *     <li>仅认证拦截器或受信任的组件应调用此方法</li>
     *     <li>设置的上下文对象应来自可信来源（如网关传递的请求头）</li>
     *     <li>不应接受外部请求直接传入的 UserContext 对象</li>
     * </ul>
     *
     * @param userContext 要设置的用户上下文对象，不能为 null
     */
    public static void set(UserContext userContext) {
        THREAD_LOCAL.set(userContext);
    }

    /**
     * 清理当前线程的用户上下文，释放资源。
     *
     * <p><b>必须在请求结束时调用</b>，以防止以下问题：</p>
     * <ul>
     *     <li><b>内存泄漏：</b>InheritableThreadLocal 在线程池场景下不会自动清理，
     *         线程复用时旧的上下文对象会一直驻留内存</li>
     *     <li><b>上下文污染：</b>线程复用时，新请求可能读取到上一个请求的用户上下文，
     *         导致越权访问或数据错乱</li>
     *     <li><b>数据不一致：</b>并发场景下，多个请求可能共享同一个线程的上下文</li>
     * </ul>
     *
     * <p><b>调用时机：</b>在 {@link org.springframework.web.servlet.HandlerInterceptor#afterCompletion} 中调用。
     * 无论请求成功还是异常，都必须执行此清理操作。</p>
     */
    public static void cleanUp() {
        THREAD_LOCAL.remove();
    }
}