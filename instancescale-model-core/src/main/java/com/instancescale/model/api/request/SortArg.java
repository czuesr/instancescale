package com.instancescale.model.api.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotBlank;
import java.io.Serial;
import java.io.Serializable;

/**
 * 排序参数封装类，用于定义查询结果的排序规则。
 * <p>
 * 支持指定排序字段和排序方向（升序/降序）。
 * 可配合分页参数使用，实现有序分页查询。
 * </p>
 *
 * <p>使用示例：</p>
 * <pre>
 * // 按创建时间降序排列
 * SortArg sort = SortArg.builder()
 *     .field("create_time")
 *     .isAsc(false)
 *     .build();
 *
 * // 按名称升序排列
 * SortArg sort = SortArg.builder()
 *     .field("name")
 *     .isAsc(true)
 *     .build();
 * </pre>
 *
 * @author InstanceScale
 * @date 2026/3/21  1:39
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SortArg implements Serializable {

    /**
     * 序列化版本号，用于保证序列化和反序列化的兼容性。
     */
    @Serial
    private final static long serialVersionUID = 674123456789012345L;

    /**
     * 排序字段名称，不允许为空。
     * <p>通常为数据库列名或驼峰命名的字段名，如 "create_time"、"name" 等。</p>
     */
    @NotBlank
    @Schema(description = "排序字段", requiredMode = Schema.RequiredMode.REQUIRED)
    private String field;

    /**
     * 排序方向标识。
     * <p>true 表示升序（ASC），false 表示降序（DESC）。默认为降序。</p>
     */
    @Schema(description = "排序顺序, 降序 false, 升序： true", requiredMode = Schema.RequiredMode.REQUIRED)
    private boolean isAsc;
}
