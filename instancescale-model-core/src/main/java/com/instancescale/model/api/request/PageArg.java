package com.instancescale.model.api.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotNull;
import java.io.Serial;
import java.io.Serializable;

/**
 * 分页参数封装类，用于管理端分页查询场景。
 * <p>
 * 包含每页大小（pageSize）和页码（pageNum）两个必填参数。
 * 使用 Long 类型以支持大偏移量分页场景。
 * </p>
 *
 * <p>使用示例：</p>
 * <pre>
 * PageArg pageArg = PageArg.builder()
 *     .pageSize(20L)
 *     .pageNum(1L)
 *     .build();
 * </pre>
 *
 * @author InstanceScale
 * @date 2026/3/21  1:38
 */
@Data
@NoArgsConstructor
public class PageArg implements Serializable {

    /**
     * 序列化版本号，用于保证序列化和反序列化的兼容性。
     */
    @Serial
    private static final long serialVersionUID = 674123456789012345L;

    /**
     * 每页显示的记录数量，不允许为空。
     * <p>建议设置合理范围，避免一次查询过多数据导致性能问题。</p>
     */
    @NotNull
    @Schema(description = "页码", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long pageSize;

    /**
     * 当前页码（从1开始），不允许为空。
     * <p>第1页对应 pageNum = 1。</p>
     */
    @NotNull
    @Schema(description = "页码", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long pageNum;

    /**
     * 全参构造。pageSize 超过 {@link PageRequest#MAX_PAGE_SIZE} 时截断为 200。
     *
     * @param pageSize 每页大小
     * @param pageNum  当前页码
     */
    @Builder
    public PageArg(Long pageSize, Long pageNum) {
        this.pageSize = capPageSize(pageSize);
        this.pageNum = pageNum;
    }

    /**
     * 读取每页大小。超过 {@link PageRequest#MAX_PAGE_SIZE} 时返回 200。
     *
     * @return 截断后的每页大小
     */
    public Long getPageSize() {
        return capPageSize(pageSize);
    }

    /**
     * 设置每页大小。超过 {@link PageRequest#MAX_PAGE_SIZE} 时截断为 200。
     *
     * @param pageSize 每页大小
     */
    public void setPageSize(Long pageSize) {
        this.pageSize = capPageSize(pageSize);
    }

    /**
     * 使用时将 pageSize 限制在 {@link PageRequest#MAX_PAGE_SIZE} 以内。
     *
     * @param pageSize 原始每页大小
     * @return 不超过 200 的每页大小；null 原样返回
     */
    private static Long capPageSize(Long pageSize) {
        if (pageSize == null || pageSize <= PageRequest.MAX_PAGE_SIZE) {
            return pageSize;
        }
        return (long) PageRequest.MAX_PAGE_SIZE;
    }
}
