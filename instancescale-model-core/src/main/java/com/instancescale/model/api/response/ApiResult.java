package com.instancescale.model.api.response;

import com.instancescale.model.errorcode.BaseErrorCode;
import com.instancescale.model.errorcode.ErrorCode;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * API统一响应结果封装类。
 * <p>
 * 所有对外暴露的接口都应使用此类作为响应体，保证响应格式的一致性。
 * 包含三个核心字段：状态码（code）、提示消息（message）、业务数据（data）。
 * </p>
 *
 * <p>使用示例：</p>
 * <pre>
 * // 成功响应（带数据）
 * ApiResult&lt;UserDTO&gt; result = ApiResult.success(userDTO);
 *
 * // 成功响应（无数据）
 * ApiResult&lt;Void&gt; result = ApiResult.success();
 *
 * // 默认错误响应
 * ApiResult&lt;Void&gt; result = ApiResult.error();
 *
 * // 自定义错误消息
 * ApiResult&lt;Void&gt; result = ApiResult.error("用户不存在");
 *
 * // 使用ErrorCode枚举
 * ApiResult&lt;Void&gt; result = ApiResult.error(BaseErrorCode.INVALID_PARAMETER, "参数格式错误");
 *
 * // 错误响应携带数据（如部分处理结果）
 * ApiResult&lt;List&lt;ErrorDetail&gt;&gt; result = ApiResult.error("VALIDATE_FAIL", "校验失败", errorList);
 * </pre>
 *
 * @param <T> 响应数据的泛型类型
 * @author InstanceScale
 * @date 2025/10/4  20:21
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApiResult<T> {

    /**
     * 响应状态码，用于标识请求处理结果。
     * <p>成功时通常为 "OK"，失败时为具体的错误码。</p>
     */
    private String code;

    /**
     * 响应提示消息，面向用户的人类可读描述。
     * <p>成功时为 "OK"，失败时为对应的错误描述信息。</p>
     */
    private String message;

    /**
     * 响应业务数据，泛型类型由调用方指定。
     * <p>仅在成功响应或部分错误场景下携带数据，失败时可能为 null。</p>
     */
    private T data;

    /**
     * 构建成功响应（携带业务数据）。
     *
     * @param <T>    数据类型
     * @param data   业务数据
     * @return 包装后的成功响应对象
     */
    public static <T> ApiResult<T> success(T data) {
        ApiResult<T> result = new ApiResult<>();
        result.setCode(BaseErrorCode.OK.getErrorCode());
        result.setMessage(BaseErrorCode.OK.getErrorMsg());
        result.setData(data);
        return result;
    }

    /**
     * 构建成功响应（无业务数据）。
     * <p>适用于删除、更新等不需要返回数据的操作。</p>
     *
     * @param <T> 数据类型（通常为 Void）
     * @return 包装后的成功响应对象，data 为 null
     */
    public static <T> ApiResult<T> success() {
        ApiResult<T> result = new ApiResult<>();
        result.setCode(BaseErrorCode.OK.getErrorCode());
        result.setMessage(BaseErrorCode.OK.getErrorMsg());
        result.setData(null);
        return result;
    }

    /**
     * 构建默认错误响应，使用 {@link BaseErrorCode#SERVICE_ERROR} 作为错误码。
     *
     * @param <T> 数据类型（通常为 Void）
     * @return 包装后的错误响应对象
     */
    public static <T> ApiResult<T> error() {
        ApiResult<T> result = new ApiResult<>();
        result.setCode(BaseErrorCode.SERVICE_ERROR.getErrorCode());
        result.setMessage(BaseErrorCode.SERVICE_ERROR.getErrorMsg());
        result.setData(null);
        return result;
    }

    /**
     * 构建错误响应，使用 {@link BaseErrorCode#SERVICE_ERROR} 作为错误码，自定义错误消息。
     *
     * @param <T>      数据类型（通常为 Void）
     * @param errorMsg 自定义错误描述信息
     * @return 包装后的错误响应对象
     */
    public static <T> ApiResult<T> error(String errorMsg) {
        ApiResult<T> result = new ApiResult<>();
        result.setCode(BaseErrorCode.SERVICE_ERROR.getErrorCode());
        result.setMessage(errorMsg);
        result.setData(null);
        return result;
    }

    /**
     * 构建错误响应，使用指定的 {@link ErrorCode} 枚举和自定义错误消息。
     *
     * @param <T>       数据类型
     * @param errorCode 错误码枚举实例
     * @param errorMsg  自定义错误描述信息
     * @return 包装后的错误响应对象
     */
    public static <T> ApiResult<T> error(ErrorCode errorCode, String errorMsg) {
        ApiResult<T> result = new ApiResult<>();
        result.setCode(errorCode.getErrorCode());
        result.setMessage(errorMsg);
        return result;
    }

    /**
     * 构建错误响应，直接指定错误码字符串和错误消息。
     *
     * @param <T>      数据类型
     * @param code     错误码字符串
     * @param errorMsg 错误描述信息
     * @return 包装后的错误响应对象
     */
    public static <T> ApiResult<T> error(String code, String errorMsg) {
        ApiResult<T> result = new ApiResult<>();
        result.setCode(code);
        result.setMessage(errorMsg);
        return result;
    }

    /**
     * 构建错误响应，携带业务数据（如部分处理结果或错误详情）。
     *
     * @param <T>      数据类型
     * @param code     错误码字符串
     * @param errorMsg 错误描述信息
     * @param data     错误场景下返回的业务数据
     * @return 包装后的错误响应对象
     */
    public static <T> ApiResult<T> error(String code, String errorMsg, T data) {
        ApiResult<T> result = new ApiResult<>();
        result.setCode(code);
        result.setMessage(errorMsg);
        result.setData(data);
        return result;
    }
}