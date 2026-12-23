package com.instancescale.common.utils;

import com.instancescale.model.errorcode.ErrorCode;
import com.instancescale.model.exception.InstanceScaleException;
import org.apache.commons.lang3.StringUtils;

/**
 * 断言工具类，提供基于 {@link InstanceScaleException} 的参数校验方法。
 *
 * <p>与 Java 标准库的 {@link java.lang.Assert} 不同，此工具类在断言失败时
 * 抛出业务异常 {@link InstanceScaleException}，携带指定的错误码和错误信息，
 * 便于统一异常处理和前端错误提示。</p>
 *
 * <p>典型使用场景：</p>
 * <ul>
 *     <li>在业务方法入口校验参数合法性</li>
 *     <li>在切面中校验用户上下文等前置条件</li>
 *     <li>在工具方法中进行防御性编程</li>
 * </ul>
 *
 * <p><b>与标准 Assert 的区别：</b></p>
 * <ul>
 *     <li>标准 Assert：抛出 {@link IllegalArgumentException} 或 {@link IllegalStateException}，无错误码</li>
 *     <li>AssertUtil：抛出 {@link InstanceScaleException}，携带错误码和错误信息，可被全局异常处理器捕获</li>
 * </ul>
 *
 * <p><b>使用建议：</b></p>
 * <ul>
 *     <li>优先使用 {@link #notNull} 和 {@link #notBlank} 进行参数校验</li>
 *     <li>错误码应使用统一的枚举定义（如 {@link com.instancescale.model.errorcode.BaseErrorCode}）</li>
 *     <li>错误信息应简洁明了，便于前端展示</li>
 * </ul>
 *
 * @author InstanceScale
 * @see com.instancescale.model.exception.InstanceScaleException
 * @see com.instancescale.model.errorcode.ErrorCode
 * @see com.instancescale.common.exception.GlobalExceptionHandler
 */
public class AssertUtil {

    /**
     * 断言布尔值为 true。
     *
     * <p>当 {@code value} 为 false 时，抛出带有指定错误码和错误信息的业务异常。</p>
     *
     * <p><b>使用场景：</b></p>
     * <ul>
     *     <li>校验业务条件是否满足（如余额是否充足、库存是否足够等）</li>
     *     <li>校验数据状态是否合法（如订单状态是否为待支付等）</li>
     * </ul>
     *
     * @param value        待校验的布尔值
     * @param errorCode    错误码，用于标识异常类型
     * @param errorMessage 错误提示信息
     * @throws InstanceScaleException 当 {@code value} 为 false 时抛出
     */
    public static void isTrue(boolean value, ErrorCode errorCode, String errorMessage) {
        if (!value) {
            throw new InstanceScaleException(errorCode, errorMessage);
        }
    }

    /**
     * 断言布尔值为 false。
     *
     * <p>当 {@code value} 为 true 时，抛出带有指定错误码和错误信息的业务异常。</p>
     *
     * <p><b>使用场景：</b></p>
     * <ul>
     *     <li>校验业务条件是否不满足（如订单是否未支付、用户是否未激活等）</li>
     *     <li>校验数据状态是否不合法（如用户名是否已存在等）</li>
     * </ul>
     *
     * @param value        待校验的布尔值
     * @param errorCode    错误码
     * @param errorMessage 错误提示信息
     * @throws InstanceScaleException 当 {@code value} 为 true 时抛出
     */
    public static void isFalse(boolean value, ErrorCode errorCode, String errorMessage) {
        if (value) {
            throw new InstanceScaleException(errorCode, errorMessage);
        }
    }

    /**
     * 断言对象不为 null。
     *
     * <p>当 {@code value} 为 null 时，抛出带有指定错误码和错误信息的业务异常。</p>
     *
     * <p><b>使用场景：</b></p>
     * <ul>
     *     <li>校验方法参数不为 null（如用户ID、订单号等）</li>
     *     <li>校验查询结果不为 null（如数据是否存在）</li>
     *     <li>在校验切面中校验用户上下文是否已设置</li>
     * </ul>
     *
     * @param value        待校验的对象
     * @param errorCode    错误码
     * @param errorMessage 错误提示信息
     * @throws InstanceScaleException 当 {@code value} 为 null 时抛出
     */
    public static void notNull(Object value, ErrorCode errorCode, String errorMessage) {
        if (value == null) {
            throw new InstanceScaleException(errorCode, errorMessage);
        }
    }

    /**
     * 断言对象不为 null，使用错误码中的默认错误信息。
     *
     * <p>与 {@link #notNull(Object, ErrorCode, String)} 类似，但使用错误码的 errorMsg 字段作为异常信息。</p>
     *
     * <p><b>使用场景：</b>当错误码已包含合适的错误信息时，可以使用此方法简化调用。</p>
     *
     * @param value     待校验的对象
     * @param errorCode 错误码，其 errorMsg 字段将作为异常信息
     * @throws InstanceScaleException 当 {@code value} 为 null 时抛出
     */
    public static void notNull(Object value, ErrorCode errorCode) {
        if (value == null) {
            throw new InstanceScaleException(errorCode, errorCode.getErrorMsg());
        }
    }

    /**
     * 断言字符串不为空白（不为 null、空字符串或仅包含空白字符）。
     *
     * <p>使用 {@link StringUtils#isBlank} 进行判断，等价于 {@code value != null && !value.trim().isEmpty()}。</p>
     *
     * <p><b>使用场景：</b></p>
     * <ul>
     *     <li>校验必填字符串参数（如用户名、密码、手机号等）</li>
     *     <li>校验权限编码是否为空</li>
     *     <li>在校验切面中校验用户编号是否已设置</li>
     * </ul>
     *
     * @param value        待校验的字符串
     * @param errorCode    错误码
     * @param errorMessage 错误提示信息
     * @throws InstanceScaleException 当 {@code value} 为空白字符串时抛出
     */
    public static void notBlank(String value, ErrorCode errorCode, String errorMessage) {
        if (StringUtils.isBlank(value)) {
            throw new InstanceScaleException(errorCode, errorMessage);
        }
    }
}
