package com.instancescale.model.exception;

import com.instancescale.model.errorcode.ErrorCode;
import lombok.Getter;

/**
 * 框架统一业务异常类，继承自 {@link RuntimeException}。
 * <p>
 * 所有业务层异常都应抛出此异常（或其子类），确保异常信息包含错误码和错误描述，
 * 便于全局异常处理器统一捕获并返回标准化的错误响应。
 * </p>
 *
 * <p>使用示例：</p>
 * <pre>
 * // 方式一：使用ErrorCode枚举
 * throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER);
 *
 * // 方式二：使用ErrorCode枚举并自定义错误消息
 * throw new InstanceScaleException(BaseErrorCode.SERVICE_ERROR, "数据库连接失败");
 *
 * // 方式三：携带原始异常（保留异常链）
 * throw new InstanceScaleException(BaseErrorCode.SERVICE_ERROR, "处理失败", cause);
 *
 * // 方式四：直接使用错误码字符串
 * throw new InstanceScaleException("CUSTOM_CODE", "自定义错误");
 * </pre>
 *
 * @author InstanceScale
 * @date 2026/3/8  18:44
 */
@Getter
public class InstanceScaleException extends RuntimeException {

    /**
     * 错误码标识符，用于标识具体的错误类型。
     * <p>该字段在构造时确定，后续不可变。</p>
     */
    private final String errorCode;

    /**
     * 构造方法：使用自定义错误码字符串和错误信息。
     *
     * @param errorCode 错误码字符串标识，如 "CUSTOM_ERROR"
     * @param errorMsg  错误描述信息，如 "自定义业务异常"
     */
    public InstanceScaleException(String errorCode, String errorMsg) {
        super(errorMsg);
        this.errorCode = errorCode;
    }

    /**
     * 构造方法：使用 {@link ErrorCode} 枚举和自定义错误信息。
     * <p>当需要覆盖默认错误信息但保留错误码时使用。</p>
     *
     * @param errorCode 错误码枚举实例，如 {@link com.instancescale.model.errorcode.BaseErrorCode#SERVICE_ERROR}
     * @param errorMsg  自定义错误描述信息，将覆盖枚举中的默认消息
     */
    public InstanceScaleException(ErrorCode errorCode, String errorMsg) {
        super(errorMsg);
        this.errorCode = errorCode.getErrorCode();
    }

    /**
     * 构造方法：使用 {@link ErrorCode} 枚举的默认错误信息。
     *
     * @param errorCode 错误码枚举实例，错误信息直接取自该枚举的 {@code getErrorMsg()} 方法
     */
    public InstanceScaleException(ErrorCode errorCode) {
        super(errorCode.getErrorMsg());
        this.errorCode = errorCode.getErrorCode();
    }

    /**
     * 获取错误码标识符。
     *
     * @return 错误码字符串
     */
    public String getErrorCode() {
        return errorCode;
    }

    /**
     * 构造方法：使用 {@link ErrorCode} 枚举、自定义错误信息和原始异常。
     * <p>用于包装底层异常，保留完整的异常链信息，便于问题排查。</p>
     *
     * @param errorCode 错误码枚举实例
     * @param errorMsg  自定义错误描述信息
     * @param cause     原始异常对象，将作为此异常的 cause
     */
    public InstanceScaleException(ErrorCode errorCode, String errorMsg, Throwable cause) {
        super(errorMsg, cause);
        this.errorCode = errorCode.getErrorCode();
    }
}
