package com.instancescale.model.constants;

/**
 * HTTP请求头常量定义接口。
 * <p>
 * 集中管理自定义HTTP请求头的名称常量，用于网关、Filter、Interceptor等组件
 * 读取和传递用户身份信息和权限数据。
 * </p>
 *
 * @author InstanceScale
 * @date 2026/5/23  17:47
 */
public interface HeadConstants {

    /**
     * 用户编号请求头，携带当前登录用户的唯一编号。
     * <p>由网关或认证服务在请求链路中注入。</p>
     */
    public static final String USER_NO = "user_no";

    /**
     * 用户名称请求头，携带当前登录用户的显示名称。
     * <p>用于日志记录、操作审计等场景。</p>
     */
    public static final String USER_NAME = "user_name";

    /**
     * 用户权限列表请求头，携带当前用户的功能权限标识。
     * <p>通常为逗号分隔的权限编码字符串，用于细粒度权限控制。</p>
     */
    public static final String USER_PERMISSIONS = "user_permissions";
}
