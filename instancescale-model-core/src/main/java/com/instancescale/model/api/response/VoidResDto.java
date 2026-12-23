package com.instancescale.model.api.response;

import tools.jackson.databind.annotation.JsonSerialize;

import java.io.Serial;
import java.io.Serializable;

/**
 * 空响应数据传输对象（Void Response DTO）。
 * <p>
 * 当接口不需要返回业务数据时，使用此类作为 {@link ApiResult} 的泛型参数。
 * 提供单例常量 {@link #VOID}，避免重复创建对象。
 * </p>
 *
 * <p>使用示例：</p>
 * <pre>
 * // 接口返回空响应
 * public ApiResult&lt;VoidResDto&gt; delete(Long id) {
 *     service.delete(id);
 *     return ApiResult.success(VoidResDto.VOID);
 * }
 * </pre>
 *
 * @author InstanceScale
 * @date 2026/3/16  23:00
 */
@JsonSerialize
public class VoidResDto implements Serializable {

    /**
     * 序列化版本号，用于保证序列化和反序列化的兼容性。
     */
    @Serial
    private static final long serialVersionUID = 674123456789012345L;

    /**
     * 单例空响应实例，全局复用，避免重复创建。
     * <p>所有不需要返回数据的接口统一使用此常量。</p>
     */
    public static final VoidResDto VOID = new VoidResDto();
}
