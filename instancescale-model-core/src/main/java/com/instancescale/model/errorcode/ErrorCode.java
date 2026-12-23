package com.instancescale.model.errorcode;

/**
 * 错误码接口，所有业务错误码枚举类都必须实现此接口。
 * <p>
 * 该接口定义了错误码体系的统一契约，包括错误码标识和错误描述信息。
 * 通过实现此接口，可以实现统一的错误处理和错误响应格式。
 * </p>
 *
 * <p>使用示例：</p>
 * <pre>
 * public enum MyErrorCode implements ErrorCode {
 *     BUSINESS_ERROR("BIZ_001", "业务处理异常");
 *
 *     private final String code;
 *     private final String message;
 *
 *     MyErrorCode(String code, String message) {
 *         this.code = code;
 *         this.message = message;
 *     }
 *
 *     public String getErrorCode() { return code; }
 *     public String getErrorMsg() { return message; }
 * }
 * </pre>
 */
public interface ErrorCode {

    /**
     * 获取错误码标识符。
     * <p>
     * 错误码通常使用字符串常量表示，用于在系统间传递和识别具体的错误类型。
     * 例如："OK"、"SERVICE_ERROR"、"INVALID_PARAMETER" 等。
     * </p>
     *
     * @return 错误码字符串标识，例如 "SERVICE_ERROR"
     */
    String  getErrorCode();

    /**
     * 获取错误描述信息（面向用户的人类可读消息）。
     * <p>
     * 该消息通常用于在API响应中向调用方展示错误原因，
     * 建议使用中文描述以便国内用户理解。
     * </p>
     *
     * @return 错误描述信息，例如 "服务异常"、"参数异常"
     */
    String getErrorMsg();
}