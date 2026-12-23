package com.instancescale.model.errorcode;

/**
 * 基础错误码枚举，定义了系统通用的错误码。
 * <p>
 * 该枚举实现了 {@link ErrorCode} 接口，包含了系统运行过程中常见的错误类型，
 * 如服务异常、参数校验失败、认证授权相关错误等。所有模块共用的错误码应在此定义，
 * 特定业务模块的错误码应单独定义并实现 {@link ErrorCode} 接口。
 * </p>
 *
 * @author InstanceScale
 * @date 2026/3/16  22:52
 */
public enum BaseErrorCode implements ErrorCode  {

    /** 操作成功，无错误 */
    OK("OK", "OK"),

    /** 服务内部异常，如空指针、数组越界等未预期的运行时错误 */
    SERVICE_ERROR("SERVICE_ERROR", "服务异常"),

    /** 请求参数校验失败，如必填字段缺失、格式不正确等 */
    INVALID_PARAMETER("INVALID_PARAMETER", "参数异常"),

    /** 微服务间RPC远程调用失败，如网络超时、服务不可用等 */
    RPC_EXCEPTION("RPC_EXCEPTION", "服务间调用异常"),

    /** 分布式锁获取失败，通常在高并发场景下资源竞争时触发 */
    LOCK_FAILED("LOCK_FAILED", "加锁失败"),

    /** 防重复提交触发，提示用户操作正在处理中需等待 */
    PREVENT_DUPLICATION("PREVENT_DUPLICATION", "操作处理中，请稍后重试"),

    /** 访问令牌（AccessToken）为空，未携带认证信息 */
    ACCESS_TOKEN_IS_EMPTY("ACCESS_TOKEN_IS_EMPTY", "Token为空"),

    /** 访问令牌（AccessToken）已过期，需重新获取 */
    ACCESS_TOKEN_EXPIRED("ACCESS_TOKEN_EXPIRED", "Token过期"),

    /** 刷新令牌（RefreshToken）为空，无法刷新访问令牌 */
    REFRESH_TOKEN_IS_EMPTY("REFRESH_TOKEN_IS_EMPTY", "RefreshToken为空"),

    /** 刷新令牌（RefreshToken）已过期，需用户重新登录 */
    REFRESH_TOKEN_EXPIRED("REFRESH_TOKEN_EXPIRED", "RefreshToken过期"),

    /** 用户未登录，访问需要登录态的接口时触发 */
    USER_NOT_LOGIN("USER_NOT_LOGIN", "用户未登录，请先登录"),

    /** 管理员未登录，访问管理端接口时触发 */
    ADMIN_NOT_LOGIN("ADMIN_NOT_LOGIN", "管理员未登录，请先登录"),

    /** 文件操作异常，如上传、下载、读写文件失败 */
    FILE_OP_ERROR("FILE_OP_ERROR", "文件操作错误"),

    /** 功能权限不足，用户无权执行该操作 */
    ACCESS_DENIED_BY_FUNCTION_CODE("ACCESS_DENIED_BY_FUNCTION_CODE", "功能权限拒绝"),

    /** 请求的 HTTP 接口或静态资源不存在 */
    RESOURCE_NOT_FOUND("RESOURCE_NOT_FOUND", "接口不存在"),

    /** 请求方法不被该接口支持 */
    METHOD_NOT_ALLOWED("METHOD_NOT_ALLOWED", "请求方法不支持"),

    /** 请求体或上传文件超过上限 */
    PAYLOAD_TOO_LARGE("PAYLOAD_TOO_LARGE", "请求体过大"),

    /** 请求 Content-Type 不被支持 */
    UNSUPPORTED_MEDIA_TYPE("UNSUPPORTED_MEDIA_TYPE", "请求 Content-Type 不支持"),

    /** 无法按客户端 Accept 生成响应 */
    NOT_ACCEPTABLE("NOT_ACCEPTABLE", "响应类型不可接受"),
    ;

    /**
     * 错误码唯一标识符，用于系统间传递和识别错误类型。
     * <p>通常采用大写蛇形命名法（SCREAMING_SNAKE_CASE），如 "SERVICE_ERROR"。</p>
     */
    private final String errorCode;

    /**
     * 错误描述信息，面向用户的人类可读消息。
     * <p>通常使用中文描述，便于用户理解错误原因。</p>
     */
    private final String errorMsg;

    /**
     * 构造函数，初始化错误码和错误信息。
     *
     * @param code    错误码唯一标识符，如 "SERVICE_ERROR"
     * @param message 错误描述信息，如 "服务异常"
     */
    BaseErrorCode(String code, String message) {
        this.errorCode = code;
        this.errorMsg = message;
    }

    /**
     * 获取错误码标识符。
     *
     * @return 错误码字符串，如 "SERVICE_ERROR"
     */
    @Override
    public String getErrorCode() {
        return this.errorCode;
    }

    /**
     * 获取错误描述信息。
     *
     * @return 错误描述字符串，如 "服务异常"
     */
    @Override
    public String getErrorMsg() {
        return this.errorMsg;
    }
}
