package com.instancescale.feign.fallback;
import com.instancescale.model.api.response.ApiResult;
import lombok.Getter;

import java.util.Collections;
import java.util.List;

/**
 * Feign 降级响应工厂工具类
 * ============================================================
 * 提供一系列静态工厂方法，快速构建各种类型的降级响应。
 * 所有方法都返回 ApiResult 类型，确保降级响应与正常响应格式一致。
 *
 * 设计原则：
 * 1. 降级响应必须有明确的错误码（SERVICE_UNAVAILABLE 或 FALLBACK）
 * 2. 降级响应必须有描述性的错误消息（便于前端展示友好提示）
 * 3. 降级响应可以携带默认值（降级数据优于完全报错）
 *
 * 使用场景：
 * - 服务暂时不可用时返回空列表，避免前端空指针
 * - 数据查询降级时返回默认值，保证业务流程不中断
 * - 布尔值降级返回 false，遵循安全默认原则
 *
 * 示例：
 *   return FallbackResponse.emptyList("order-service");
 *   // 返回：ApiResult{code="FALLBACK", message="服务 [order-service] 降级处理，返回空列表", data=[]}
 */
@Getter
public final class FallbackResponse {

    /** 服务不可用错误码：表示下游服务完全无法访问 */
    private static final String SERVICE_UNAVAILABLE_CODE = "SERVICE_UNAVAILABLE";

    /** 通用降级错误码：表示触发了降级策略但服务可能部分可用 */
    private static final String FALLBACK_CODE = "FALLBACK";

    /** 私有构造函数，防止工具类被实例化 */
    private FallbackResponse() {
    }

    /**
     * 生成"服务不可用"降级响应
     * 适用于下游服务完全无法访问的场景。
     *
     * @param serviceName 不可用的服务名称
     * @param <T>         响应数据类型
     * @return 标准化的服务不可用响应（data=null）
     */
    public static <T> ApiResult<T> serviceUnavailable(String serviceName) {
        return ApiResult.error(SERVICE_UNAVAILABLE_CODE, String.format("服务 [%s] 暂时不可用，请稍后重试", serviceName), null);
    }

    /**
     * 生成"服务不可用"降级响应（自定义消息）
     *
     * @param serviceName 不可用的服务名称
     * @param message     自定义错误消息
     * @param <T>         响应数据类型
     * @return 标准化的服务不可用响应
     */
    public static <T> ApiResult<T> serviceUnavailable(String serviceName, String message) {
        return ApiResult.error(SERVICE_UNAVAILABLE_CODE, String.format("服务 [%s] %s", serviceName, message), null);
    }

    /**
     * 返回空列表的降级响应
     * 常见于查询列表接口降级，避免前端收到 null 导致 NPE。
     *
     * @param serviceName 降级的服务名称
     * @param <T>         列表元素类型
     * @return data=[] 的降级响应
     */
    public static <T> ApiResult<List<T>> emptyList(String serviceName) {
        return ApiResult.error(FALLBACK_CODE, String.format("服务 [%s] 降级处理，返回空列表", serviceName), Collections.emptyList());
    }

    /**
     * 返回默认值的降级响应
     * 适用于有合理默认值的场景（如配置查询降级返回默认配置）。
     *
     * @param serviceName  降级的服务名称
     * @param defaultValue 降级时返回的默认值
     * @param <T>          响应数据类型
     * @return data=defaultValue 的降级响应
     */
    public static <T> ApiResult<T> withDefault(String serviceName, T defaultValue) {
        return ApiResult.error(FALLBACK_CODE, String.format("服务 [%s] 降级处理，返回默认值", serviceName), defaultValue);
    }

    /**
     * 返回 null 的降级响应
     * 最简降级形式，data 为 null。
     */
    public static <T> ApiResult<T> nullable(String serviceName) {
        return ApiResult.error(FALLBACK_CODE, String.format("服务 [%s] 降级处理，返回空值", serviceName), null);
    }

    /**
     * 返回 false 的降级响应
     * 适用于权限/开关类查询接口降级，默认不放行。
     */
    public static ApiResult<Boolean> booleanFalse(String serviceName) {
        return ApiResult.error(FALLBACK_CODE, String.format("服务 [%s] 降级处理，默认返回 false", serviceName), false);
    }

    /**
     * 返回 true 的降级响应（谨慎使用）
     * 仅适用于降级时需放行的场景（如灰度开关查询降级时默认开启）。
     */
    public static ApiResult<Boolean> booleanTrue(String serviceName, String reason) {
        return ApiResult.error(FALLBACK_CODE, String.format("服务 [%s] 降级处理 (%s)，默认返回 true", serviceName, reason), true);
    }

    /**
     * 返回 0（int）的降级响应
     * 适用于计数/金额类接口降级。
     */
    public static ApiResult<Integer> zeroInt(String serviceName) {
        return ApiResult.error(FALLBACK_CODE, String.format("服务 [%s] 降级处理，返回 0", serviceName), 0);
    }

    /**
     * 返回 0L（long）的降级响应
     * 适用于 ID/时间戳类接口降级。
     */
    public static ApiResult<Long> zeroLong(String serviceName) {
        return ApiResult.error(FALLBACK_CODE, String.format("服务 [%s] 降级处理，返回 0L", serviceName), 0L);
    }
}
