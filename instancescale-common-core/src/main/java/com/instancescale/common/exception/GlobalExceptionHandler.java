package com.instancescale.common.exception;

import com.instancescale.model.api.response.ApiResult;
import com.instancescale.model.exception.InstanceScaleException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

/**
 * 全局异常处理器，统一捕获和处理应用程序中的各种异常。
 *
 * <p>通过 {@link RestControllerAdvice} 注解实现全局异常拦截，
 * 将各种异常转换为统一的 {@link ApiResult} 响应格式，确保前端接收到结构一致的错误信息。</p>
 *
 * <p>处理的异常类型包括：</p>
 * <ul>
 *     <li>{@link InstanceScaleException} - 业务异常（自定义异常）</li>
 *     <li>{@link MethodArgumentNotValidException} - 参数校验异常（@Valid + @RequestBody）</li>
 *     <li>{@link org.springframework.validation.BindException} - 参数绑定异常（表单参数）</li>
 *     <li>{@link org.springframework.web.HttpRequestMethodNotSupportedException} - 请求方法不支持</li>
 *     <li>{@link MissingServletRequestParameterException} - 缺少请求参数</li>
 *     <li>{@link MethodArgumentTypeMismatchException} - 参数类型不匹配</li>
 *     <li>{@link HttpMessageNotReadableException} - 请求体解析失败（JSON 反序列化错误）</li>
 *     <li>{@link Exception} - 其他未知异常（兜底处理）</li>
 * </ul>
 *
 * <p><b>异常处理优先级：</b>Spring 会按照异常类型匹配最具体的处理器。
 * 例如，{@link InstanceScaleException} 会优先匹配 {@link #handleBusinessException}，
 * 而不会被 {@link #handleException} 捕获。</p>
 *
 * <p><b>安全注意事项：</b></p>
 * <ul>
 *     <li>兜底异常处理器（{@link #handleException}）仅返回通用错误信息，
 *         不会将内部实现细节（如堆栈信息、SQL 语句等）暴露给前端</li>
 *     <li>业务异常处理器会返回业务错误码和错误信息，这些信息应由业务团队统一管理</li>
 *     <li>参数校验异常会返回具体的字段错误信息，便于前端定位问题</li>
 * </ul>
 *
 * <p><b>日志策略：</b></p>
 * <ul>
 *     <li>业务异常：使用 warn 级别记录，因为这是预期的业务规则违反</li>
 *     <li>参数校验异常：使用 error 级别记录，因为这可能是恶意请求</li>
 *     <li>系统异常：使用 error 级别记录完整堆栈，便于排查问题</li>
 * </ul>
 *
 * @author InstanceScale
 * @see com.instancescale.model.api.response.ApiResult
 * @see com.instancescale.model.exception.InstanceScaleException
 * @see com.instancescale.common.config.GlobalExceptionHandleConfig
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 处理业务异常（{@link InstanceScaleException}）。
     *
     * <p>业务异常由应用代码主动抛出，携带错误码和错误信息，
     * 用于表示预期的业务规则违反情况（如余额不足、数据不存在等）。</p>
     *
     * <p><b>错误码映射：</b>错误码由 {@link InstanceScaleException#getErrorCode()} 返回，
     * 通常基于 {@link com.instancescale.model.errorcode.BaseErrorCode} 枚举定义。</p>
     *
     * <p><b>日志级别：</b>使用 warn 级别记录，因为这是预期的业务异常，不需要排查问题。</p>
     *
     * @param e 业务异常对象
     * @return 包含错误码和错误信息的统一响应
     * @see com.instancescale.model.exception.InstanceScaleException
     * @see com.instancescale.model.errorcode.BaseErrorCode
     */
    @ExceptionHandler(InstanceScaleException.class)
    public ResponseEntity<ApiResult<?>> handleBusinessException(InstanceScaleException e) {
        log.warn("业务异常：{}", e.getMessage());
        return ResponseEntity.status(statusOf(e.getErrorCode()))
                .body(ApiResult.error(e.getErrorCode(), e.getMessage()));
    }

    /**
     * 处理参数校验异常（@Valid + @RequestBody）。
     *
     * <p>当使用 @Valid 注解校验请求体参数时，若校验失败会抛出此异常。
     * 此方法将所有字段校验错误合并为一个字符串返回。</p>
     *
     * <p><b>错误格式：</b>返回 "字段名: 错误信息" 的格式，多个错误用逗号分隔。
     * 例如："name: 不能为空, email: 邮箱格式不正确"</p>
     *
     * <p><b>安全考虑：</b>此方法会返回具体的字段名和错误信息，
     * 帮助前端定位问题，但也可能暴露接口结构。
     * 在生产环境中应确保这些信息不会被恶意利用。</p>
     *
     * @param e 参数校验异常对象
     * @return 包含所有校验错误信息的统一响应
     */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ApiResult<Void> handleMethodArgumentNotValid(MethodArgumentNotValidException e) {
        // 将所有字段错误拼接为 "字段名: 错误信息" 的格式，用逗号分隔
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining(", "));
        log.warn("参数校验失败：{}", message);
        return ApiResult.error(com.instancescale.model.errorcode.BaseErrorCode.INVALID_PARAMETER.getErrorCode(), message);
    }

    /**
     * 处理参数绑定异常（表单参数绑定失败）。
     *
     * <p>当使用表单提交方式传递参数时，若绑定失败会抛出此异常，
     * 与 {@link MethodArgumentNotValidException} 类似但适用于表单场景。</p>
     *
     * <p><b>与 MethodArgumentNotValidException 的区别：</b></p>
     * <ul>
     *     <li>MethodArgumentNotValidException：用于 @Valid + @RequestBody（JSON 请求体）</li>
     *     <li>BindException：用于 @Valid + 表单参数（application/x-www-form-urlencoded）</li>
     * </ul>
     *
     * @param e 参数绑定异常对象
     * @return 包含所有绑定错误信息的统一响应
     */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(org.springframework.validation.BindException.class)
    public ApiResult<Void> handleBindException(org.springframework.validation.BindException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining(", "));
        log.warn("参数绑定失败：{}", message);
        return ApiResult.error(com.instancescale.model.errorcode.BaseErrorCode.INVALID_PARAMETER.getErrorCode(), message);
    }

    /**
     * 处理请求方法不支持异常。
     *
     * <p>当客户端使用不支持的 HTTP 方法（如 GET 请求访问只支持 POST 的接口）时抛出。</p>
     *
     * <p><b>安全考虑：</b>此异常可能表示客户端尝试绕过接口限制，
     * 应记录日志以便监控异常访问模式。</p>
     *
     * @param e 请求方法不支持异常对象
     * @return 包含 405 错误码的统一响应
     */
    @ResponseStatus(HttpStatus.METHOD_NOT_ALLOWED)
    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    public ApiResult<Void> handleMethodNotSupported(org.springframework.web.HttpRequestMethodNotSupportedException e) {
        log.warn("请求方法不支持：{}", e.getMessage());
        return ApiResult.error(com.instancescale.model.errorcode.BaseErrorCode.METHOD_NOT_ALLOWED,
                "请求方法 " + e.getMethod() + " 不支持");
    }

    /**
     * 处理未匹配到 Controller 的请求。Boot 默认会落到静态资源处理器并抛出该异常。
     */
    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(NoResourceFoundException.class)
    public ApiResult<Void> handleNotFound(NoResourceFoundException e) {
        log.warn("接口不存在：{}", e.getResourcePath());
        return ApiResult.error(com.instancescale.model.errorcode.BaseErrorCode.RESOURCE_NOT_FOUND,
                com.instancescale.model.errorcode.BaseErrorCode.RESOURCE_NOT_FOUND.getErrorMsg());
    }

    /**
     * 处理缺少请求参数异常。
     *
     * <p>当接口要求的必要参数未在请求中提供时抛出此异常。</p>
     *
     * <p><b>安全考虑：</b>返回参数名有助于前端定位问题，
     * 但不应返回参数的预期类型或格式，避免暴露接口细节。</p>
     *
     * @param e 缺少参数异常对象
     * @return 包含 400 错误码和缺少参数名的统一响应
     */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ApiResult<Void> handleMissingParameter(MissingServletRequestParameterException e) {
        log.warn("缺少请求参数：{}", e.getMessage());
        return ApiResult.error(com.instancescale.model.errorcode.BaseErrorCode.INVALID_PARAMETER.getErrorCode(), "缺少必要参数: " + e.getParameterName());
    }

    /**
     * 处理请求参数类型不匹配异常。
     *
     * <p>当请求参数的类型与接口定义的类型不一致时抛出（如字符串传入整数字段）。</p>
     *
     * <p><b>安全考虑：</b>返回参数名有助于前端定位问题，
     * 但不应返回预期的类型信息，避免暴露接口细节。</p>
     *
     * @param e 参数类型不匹配异常对象
     * @return 包含 400 错误码和参数名的统一响应
     */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ApiResult<Void> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        log.warn("参数类型不匹配：{}", e.getMessage());
        return ApiResult.error(com.instancescale.model.errorcode.BaseErrorCode.INVALID_PARAMETER.getErrorCode(), "参数 " + e.getName() + " 类型不正确");
    }

    /**
     * 处理缺少 multipart 字段。
     */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(org.springframework.web.multipart.support.MissingServletRequestPartException.class)
    public ApiResult<Void> handleMissingPart(org.springframework.web.multipart.support.MissingServletRequestPartException e) {
        log.warn("缺少请求部件：{}", e.getRequestPartName());
        return ApiResult.error(com.instancescale.model.errorcode.BaseErrorCode.INVALID_PARAMETER.getErrorCode(), "缺少文件字段 " + e.getRequestPartName());
    }

    /**
     * 处理上传体积超限。
     */
    @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ApiResult<Void> handleMaxUpload(org.springframework.web.multipart.MaxUploadSizeExceededException e) {
        log.warn("上传文件过大：{}", e.getMessage());
        return ApiResult.error(com.instancescale.model.errorcode.BaseErrorCode.PAYLOAD_TOO_LARGE, "上传文件过大");
    }

    /**
     * 处理不支持的 Content-Type。
     */
    @ResponseStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
    public ApiResult<Void> handleMediaTypeNotSupported(
            org.springframework.web.HttpMediaTypeNotSupportedException e) {
        log.warn("请求 Content-Type 不支持：{}", e.getContentType());
        return ApiResult.error(com.instancescale.model.errorcode.BaseErrorCode.UNSUPPORTED_MEDIA_TYPE,
                "请求 Content-Type 不支持");
    }

    /**
     * 处理无法接受的响应类型。
     */
    @ResponseStatus(HttpStatus.NOT_ACCEPTABLE)
    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotAcceptableException.class)
    public ApiResult<Void> handleMediaTypeNotAcceptable(
            org.springframework.web.HttpMediaTypeNotAcceptableException e) {
        log.warn("响应类型不可接受：{}", e.getMessage());
        return ApiResult.error(com.instancescale.model.errorcode.BaseErrorCode.NOT_ACCEPTABLE, "响应类型不可接受");
    }

    /**
     * 处理请求参数解析异常（JSON 反序列化等）。
     *
     * <p>当请求体无法正确解析为 Java 对象时抛出，如 JSON 格式错误、字段类型不匹配等。
     * 此方法会尝试提取最具体的异常原因，特别是当内部包装了 {@link InstanceScaleException} 时。</p>
     *
     * <p><b>异常链分析：</b>此方法会遍历异常链，尝试从根因中提取更有意义的错误信息。
     * 例如，如果 JSON 反序列化过程中抛出了 {@link InstanceScaleException}，
     * 则直接返回该业务异常的错误码和信息。</p>
     *
     * <p><b>安全考虑：</b>JSON 解析错误可能表示恶意请求（如注入攻击），
     * 应记录日志以便监控。返回的错误信息应避免暴露内部实现细节。</p>
     *
     * @param e 请求参数解析异常对象
     * @return 包含详细错误信息的统一响应
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResult<Void>> handleHttpMessageNotReadable(HttpMessageNotReadableException e) {
        if (tooLarge(e)) {
            log.warn("请求体过大");
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                    .body(ApiResult.error(com.instancescale.model.errorcode.BaseErrorCode.PAYLOAD_TOO_LARGE, "请求体过大"));
        }
        // 获取最具体的异常原因
        Throwable cause = e.getMostSpecificCause();
        // 如果根因是业务异常，直接返回业务异常的错误码和信息
        if (cause instanceof InstanceScaleException te) {
            return ResponseEntity.badRequest().body(ApiResult.error(te.getErrorCode(), te.getMessage()));
        }
        // 如果有具体原因信息则返回，否则返回通用提示
        log.warn("请求体无法解析: {}", cause == null ? e.getMessage() : cause.getMessage());
        return ResponseEntity.badRequest().body(
                ApiResult.error(com.instancescale.model.errorcode.BaseErrorCode.INVALID_PARAMETER, "请求参数格式错误"));
    }

    @ExceptionHandler(com.instancescale.common.web.RequestBodyTooLargeException.class)
    public ResponseEntity<ApiResult<Void>> handleRequestBodyTooLarge(
            com.instancescale.common.web.RequestBodyTooLargeException e) {
        log.warn("请求体过大：{}", e.getMessage());
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(ApiResult.error(com.instancescale.model.errorcode.BaseErrorCode.PAYLOAD_TOO_LARGE, "请求体过大"));
    }

    private static boolean tooLarge(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof com.instancescale.common.web.RequestBodyTooLargeException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    /**
     * 兜底异常处理器，捕获所有未被上述处理器捕获的异常。
     *
     * <p>记录完整的异常堆栈信息，便于排查问题。
     * 返回通用错误信息，避免将内部实现细节暴露给前端。</p>
     *
     * <p><b>安全注意事项：</b></p>
     * <ul>
     *     <li>此处理器返回的错误信息不应包含任何内部实现细节</li>
     *     <li>异常堆栈应记录到日志系统，而非返回给客户端</li>
     *     <li>在生产环境中，应监控此类异常的发生频率，及时发现系统问题</li>
     * </ul>
     *
     * <p><b>日志级别：</b>使用 error 级别记录，并输出完整堆栈（第三个参数 e），
     * 便于开发人员排查问题。</p>
     *
     * @param e 未知异常对象
     * @return 包含通用错误信息的统一响应
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResult<String>> handleException(Exception e) {
        if (isDuplicateKey(e)) {
            log.warn("唯一约束冲突：{}", e.getMessage());
            return ResponseEntity.badRequest().body(
                    ApiResult.error(com.instancescale.model.errorcode.BaseErrorCode.INVALID_PARAMETER, "数据已存在"));
        }
        if (e.getClass().getName().endsWith("OpenApiResourceNotFoundException")) {
            log.warn("OpenAPI 资源不存在：{}", e.getMessage());
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(
                    ApiResult.error(com.instancescale.model.errorcode.BaseErrorCode.RESOURCE_NOT_FOUND,
                            com.instancescale.model.errorcode.BaseErrorCode.RESOURCE_NOT_FOUND.getErrorMsg()));
        }
        if (e.getClass().getName().endsWith("RateLimitExceededException")) {
            log.warn("请求被限流：{}", e.getMessage());
            String message = e.getMessage() == null || e.getMessage().isBlank()
                    ? "请求过于频繁，请稍后再试"
                    : e.getMessage();
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header("Retry-After", retryAfterSeconds(e))
                    .body(ApiResult.error("RATE_LIMITED", message));
        }
        log.error("系统异常：{}", e.getMessage(), e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ApiResult.error("服务异常"));
    }

    private static String retryAfterSeconds(Exception e) {
        try {
            Object value = e.getClass().getMethod("getRetryAfterSeconds").invoke(e);
            return value == null ? "1" : value.toString();
        } catch (ReflectiveOperationException ignored) {
            return "1";
        }
    }

    static HttpStatus statusOf(String errorCode) {
        if (errorCode == null) {
            return HttpStatus.BAD_REQUEST;
        }
        return switch (errorCode) {
            case "USER_NOT_LOGIN", "ADMIN_NOT_LOGIN", "ACCESS_TOKEN_IS_EMPTY", "ACCESS_TOKEN_EXPIRED",
                 "REFRESH_TOKEN_IS_EMPTY", "REFRESH_TOKEN_EXPIRED" -> HttpStatus.UNAUTHORIZED;
            case "ACCESS_DENIED_BY_FUNCTION_CODE" -> HttpStatus.FORBIDDEN;
            case "RESOURCE_NOT_FOUND" -> HttpStatus.NOT_FOUND;
            case "PREVENT_DUPLICATION", "RATE_LIMITED" -> HttpStatus.TOO_MANY_REQUESTS;
            case "SERVICE_ERROR", "RPC_EXCEPTION", "FILE_OP_ERROR" -> HttpStatus.INTERNAL_SERVER_ERROR;
            case "METHOD_NOT_ALLOWED" -> HttpStatus.METHOD_NOT_ALLOWED;
            case "PAYLOAD_TOO_LARGE" -> HttpStatus.PAYLOAD_TOO_LARGE;
            case "UNSUPPORTED_MEDIA_TYPE" -> HttpStatus.UNSUPPORTED_MEDIA_TYPE;
            case "NOT_ACCEPTABLE" -> HttpStatus.NOT_ACCEPTABLE;
            default -> HttpStatus.BAD_REQUEST;
        };
    }

    private static boolean isDuplicateKey(Throwable error) {
        Throwable current = error;
        while (current != null) {
            String name = current.getClass().getName();
            if (name.endsWith("DuplicateKeyException")
                    || (current.getMessage() != null && current.getMessage().contains("duplicate key"))) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
