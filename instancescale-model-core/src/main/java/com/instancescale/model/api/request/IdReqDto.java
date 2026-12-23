package com.instancescale.model.api.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;

/**
 * ID请求参数封装类，用于需要传递资源ID的请求场景。
 * <p>
 * 适用于根据ID查询、更新、删除等操作的请求参数。
 * ID字段通过 {@link NotNull} 注解保证非空。
 * </p>
 *
 * <p>使用示例：</p>
 * <pre>
 * // 构建ID请求参数
 * IdReqDto reqDto = IdReqDto.builder().id(1001L).build();
 *
 * // 在Controller中使用
 * public ApiResult&lt;UserDTO&gt; getById(@RequestBody IdReqDto reqDto) {
 *     return ApiResult.success(service.getById(reqDto.getId()));
 * }
 * </pre>
 *
 * @author InstanceScale
 * @date 2026/3/21  1:33
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "id请求参数")
public class IdReqDto implements Serializable {

    /**
     * 序列化版本号，用于保证序列化和反序列化的兼容性。
     */
    @Serial
    private static final long serialVersionUID = 674123456789012345L;

    /**
     * 资源唯一标识ID，不允许为空。
     * <p>通常为数据库主键，类型为 Long 以支持分布式ID。</p>
     */
    @NotNull(message = "id不能为空")
    @Schema(description = "id", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;
}
