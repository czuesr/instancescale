package com.instancescale.model.api.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotNull;
import java.io.Serial;
import java.io.Serializable;

/**
 * ID响应数据传输对象。
 * <p>
 * 用于返回资源创建或查询后的ID信息。例如创建成功后返回新生成的主键ID。
 * 支持通过 {@link #of(Long)} 工厂方法快速创建实例。
 * </p>
 *
 * <p>使用示例：</p>
 * <pre>
 * // 创建资源后返回ID
 * public ApiResult&lt;IdResDto&gt; create(UserDTO userDTO) {
 *     Long id = service.create(userDTO);
 *     return ApiResult.success(IdResDto.of(id));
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
public class IdResDto implements Serializable {

    /**
     * 序列化版本号，用于保证序列化和反序列化的兼容性。
     */
    @Serial
    private static final long serialVersionUID = 674123456789012345L;

    /**
     * 资源ID，不允许为空。
     * <p>通常为数据库自增主键或分布式ID生成器生成的唯一标识。</p>
     */
    @NotNull(message = "id不能为空")
    @Schema(description = "id", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    /**
     * 工厂方法：快速创建 IdResDto 实例。
     *
     * @param id 资源ID
     * @return 新的 IdResDto 实例
     */
    public static IdResDto of(Long id) {
        return IdResDto.builder().id(id).build();
    }
}
