package com.instancescale.model.api.request;

import tools.jackson.databind.annotation.JsonDeserialize;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

import com.instancescale.model.jackson.deserialize.MultiValueMapDeserializer;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.util.MultiValueMap;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * 管理端分页查询参数封装类，支持多值查询条件。
 * <p>
 * 整合了查询条件（MultiValueMap）、分页参数（PageArg）和排序参数（SortArg），
 * 适用于管理后台的复杂列表查询场景。查询条件使用 MultiValueMap 支持同一字段传入多个值。
 * </p>
 *
 * <p>使用示例：</p>
 * <pre>
 * MultiValueMapPageQueryParam param = new MultiValueMapPageQueryParam();
 * param.setQuery(queryMap);  // 查询条件，如 {"status": ["1"], "type": ["A", "B"]}
 * param.setPageArg(PageArg.builder().pageSize(20L).pageNum(1L).build());
 * param.setSortArgs(List.of(SortArg.builder().field("create_time").isAsc(false).build()));
 * </pre>
 *
 * @author InstanceScale
 * @date 2026/3/18  23:35
 */
@Schema(description = "查询条件(仅适用于管理端)")
public class MultiValueMapPageQueryParam implements Serializable {

    /**
     * 序列化版本号，用于保证序列化和反序列化的兼容性。
     */
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 查询条件参数，使用 MultiValueMap 支持多值过滤。
     * <p>
     * Key 为查询字段名，Value 为该字段的多个过滤值。
     * 通过自定义反序列化器 {@link MultiValueMapDeserializer} 支持 JSON 数组格式。
     * </p>
     */
    @JsonDeserialize(using = MultiValueMapDeserializer.class)
    @Schema(description = "查询参数", example = "{}")
    private MultiValueMap<String, String> query;

    /**
     * 分页参数，包含页码和每页大小。
     * <p>不允许为空，必须通过 {@link Valid} 注解触发嵌套校验。</p>
     */
    @Valid
    @NotNull(message = "Parameter [query] cannot be null.")
    @Schema(description = "分页参数")
    private PageArg pageArg;

    /**
     * 排序参数列表，支持多字段排序。
     * <p>可选参数，通过 {@link Valid} 注解对每个排序元素进行校验。</p>
     */
    @Valid
    @Schema(description = "排序参数")
    private List<SortArg> sortArgs;
}
