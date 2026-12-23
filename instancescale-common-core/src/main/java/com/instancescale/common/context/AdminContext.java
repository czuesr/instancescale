package com.instancescale.common.context;

import lombok.*;

import java.io.Serializable;
import java.util.Set;

/**
 * 管理员上下文类，用于在后台管理请求处理过程中存储和传递当前登录管理员的信息。
 *
 * <p>与 {@link UserContext} 类似，但额外包含管理员特有的工号和员工姓名字段，
 * 适用于后台管理系统的权限控制和审计追踪场景。</p>
 *
 * <p>使用 {@link InheritableThreadLocal} 实现线程级别的上下文存储，
 * 支持子线程继承父线程的管理员上下文信息。</p>
 *
 * <p>管理员信息包括：工号、员工姓名、用户编号、昵称、手机号、邮箱、语言偏好、权限集合以及令牌ID。</p>
 *
 * <p><b>与 UserContext 的区别：</b></p>
 * <ul>
 *     <li>AdminContext 包含 employeeNumber（工号）和 employeeName（员工姓名）字段，
 *         用于后台管理系统的审计追踪</li>
 *     <li>AdminContext 仅由 AdminContextInterceptor 拦截 /admin/** 路径时设置</li>
 *     <li>UserContext 适用于前台用户，AdminContext 适用于后台管理员</li>
 * </ul>
 *
 * <p><b>线程安全说明：</b>同 {@link UserContext}，必须在请求结束时调用 {@link #cleanUp()} 释放资源。</p>
 *
 * <p><b>安全注意事项：</b></p>
 * <ul>
 *     <li>管理员上下文包含更敏感的操作权限，应严格控制设置时机</li>
 *     <li>管理员操作审计日志应记录完整的 employeeNumber 和操作内容</li>
 *     <li>令牌ID（tokenId）不应在日志中完整输出</li>
 * </ul>
 *
 * @author InstanceScale
 * @see UserContext
 * @see com.instancescale.common.web.intercepter.AdminContextInterceptor
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminContext implements Serializable {

    /** 序列化版本号 */
    private static final long serialVersionUID = 1L;

    /**
     * 使用 InheritableThreadLocal 存储管理员上下文，支持子线程继承。
     * <p>确保在异步操作中管理员身份信息能够正确传递。</p>
     *
     * <p><b>生命周期说明：</b></p>
     * <ul>
     *     <li>创建时机：每个 /admin/** 请求到达时，由 {@link com.instancescale.common.web.intercepter.AdminContextInterceptor#preHandle} 创建并绑定</li>
     *     <li>销毁时机：每个请求结束时，由 {@link com.instancescale.common.web.intercepter.AdminContextInterceptor#afterCompletion} 调用 {@link #cleanUp()} 移除</li>
     *     <li>继承机制：子线程通过 {@link InheritableThreadLocal} 自动继承父线程的上下文</li>
     * </ul>
     *
     * <p><b>注意：</b>使用线程池时，若线程被复用且未清理上下文，可能导致管理员信息串线。
     * 必须确保在 afterCompletion 中调用 cleanUp()。</p>
     */
    private static final InheritableThreadLocal<AdminContext> THREAD_LOCAL = new InheritableThreadLocal();

    /**
     * 管理员工号，用于唯一标识管理员身份。
     * <p>由认证服务在登录时分配，作为管理员身份的核心标识。
     * 在审计日志中应记录此字段以追踪操作来源。</p>
     */
    private String employeeNumber;

    /**
     * 管理员真实姓名，用于显示和审计。
     * <p>在后台管理界面展示操作者信息，以及在审计日志中记录操作人。</p>
     */
    private String employeeName;

    /**
     * 用户编号，可能与 employeeNumber 不同，用于系统内部标识。
     * <p>某些系统中 employeeNumber 是人事系统的工号，
     * 而 userNo 是应用系统的用户ID，两者可能不同。</p>
     */
    private String userNo;

    /**
     * 管理员昵称，用于界面展示。
     * <p>从请求头 userNickname 解码获取，可能包含中文等特殊字符。</p>
     */
    private String nickname;

    /**
     * 管理员手机号。
     * <p>从请求头 userPhone 获取，用于管理员识别和联系。</p>
     */
    private String phone;

    /**
     * 管理员邮箱地址。
     * <p>从请求头 userEmail 获取，用于通知和管理员识别。</p>
     */
    private String email;

    /**
     * 语言代码，用于后台管理界面的国际化。
     * <p>从请求头 Accept-Language 获取，后台管理界面可根据此字段返回对应语言的内容。</p>
     */
    private String languageCode;

    /**
     * 管理员拥有的功能权限编码集合。
     * <p>由认证服务在登录后注入，用于后台管理系统的权限控制。
     * 权限编码格式通常为 "模块:资源:操作"（如 "system:user:list"）。</p>
     *
     * @see com.instancescale.common.aspect.RequireFunctionPermissionAspect
     */
    private Set<String> permissions;

    /**
     * 令牌ID，用于标识管理员的登录会话。
     * <p>从请求头 token_id 解码获取，用于会话管理和令牌注销等安全场景。</p>
     *
     * <p><b>安全提示：</b>此字段包含敏感信息，不应在日志中完整输出。</p>
     */
    private String tokenId;

    /**
     * 获取当前线程的管理员上下文。
     *
     * <p>该方法从 {@link InheritableThreadLocal} 中获取当前线程绑定的管理员上下文对象。
     * 在同一线程中多次调用返回相同的上下文实例。</p>
     *
     * <p><b>使用场景：</b></p>
     * <ul>
     *     <li>在后台 Controller 方法中获取当前登录管理员信息</li>
     *     <li>在 Service 层进行业务逻辑处理时获取管理员身份</li>
     *     <li>在审计日志中记录操作者信息</li>
     * </ul>
     *
     * <p><b>注意：</b>在请求拦截器设置上下文之前调用此方法会返回 null，
     * 业务代码应确保在使用前已通过拦截器或手动设置上下文。
     * 仅 /admin/** 路径下的请求会自动设置管理员上下文。</p>
     *
     * @return 当前线程绑定的 {@link AdminContext}，若未设置则返回 null
     * @see com.instancescale.common.web.intercepter.AdminContextInterceptor#preHandle
     */
    public static AdminContext get() {
        return (AdminContext) THREAD_LOCAL.get();
    }

    /**
     * 设置当前线程的管理员上下文。
     *
     * <p>通常由拦截器在请求预处理阶段调用，业务代码不应直接调用此方法。
     * 直接设置上下文可能绕过安全校验，存在安全风险。</p>
     *
     * <p><b>安全注意事项：</b></p>
     * <ul>
     *     <li>仅认证拦截器或受信任的组件应调用此方法</li>
     *     <li>设置的上下文对象应来自可信来源（如网关传递的请求头）</li>
     *     <li>不应接受外部请求直接传入的 AdminContext 对象</li>
     *     <li>管理员上下文包含更高权限，应更严格地控制设置时机</li>
     * </ul>
     *
     * @param userContext 要设置的管理员上下文对象
     */
    public static void set(AdminContext userContext) {
        THREAD_LOCAL.set(userContext);
    }

    /**
     * 清理当前线程的管理员上下文，释放资源。
     *
     * <p><b>必须在请求结束时调用</b>，以防止以下问题：</p>
     * <ul>
     *     <li><b>内存泄漏：</b>InheritableThreadLocal 在线程池场景下不会自动清理，
     *         线程复用时旧的上下文对象会一直驻留内存</li>
     *     <li><b>上下文污染：</b>线程复用时，新请求可能读取到上一个请求的管理员上下文，
     *         导致越权访问或数据错乱</li>
     *     <li><b>权限提升：</b>如果管理员上下文未清理，普通用户请求可能被误认为管理员操作</li>
     * </ul>
     *
     * <p><b>调用时机：</b>在 {@link org.springframework.web.servlet.HandlerInterceptor#afterCompletion} 中调用。
     * 无论请求成功还是异常，都必须执行此清理操作。</p>
     *
     * <p><b>安全影响：</b>管理员上下文残留可能导致严重的安全问题，
     * 如普通用户被误认为管理员、审计日志记录错误的操作者等。</p>
     */
    public static void cleanUp() {
        THREAD_LOCAL.remove();
    }
}