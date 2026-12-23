package com.instancescale.model.api.response;

import com.instancescale.model.api.request.PageRequest;
import lombok.Data;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

/**
 * 分页查询响应结果封装类。
 * <p>
 * 封装了分页查询返回的所有信息，包括分页元数据（当前页、每页大小、总记录数、总页数）
 * 和当前页的数据列表。支持泛型，可包装任意类型的数据。
 * </p>
 *
 * <p>使用示例：</p>
 * <pre>
 * // 构建分页响应
 * PageResponse&lt;UserDTO&gt; page = new PageResponse<>(1, 10, 100, 10, userList);
 *
 * // 或使用两参构造（仅设置分页参数，数据后续填充）
 * PageResponse&lt;UserDTO&gt; page = new PageResponse<>(1, 10);
 * page.setTotalSize(100);
 * page.setTotalPages(10);
 * page.setResult(userList);
 * </pre>
 *
 * @param <T> 分页数据元素的泛型类型
 * @author InstanceScale
 * @date 2025/10/5  23:43
 */
@Data
public class PageResponse<T> implements Serializable {

    /**
     * 当前页码，从1开始计数。
     */
    private int currentPage;

    /**
     * 每页显示的记录数量。
     */
    private int pageSize;

    /**
     * 查询结果的总记录数。
     */
    private long totalSize;

    /**
     * 根据总记录数和每页大小计算得出的总页数。
     */
    private long totalPages;

    /**
     * 当前页在总结果集中的起始位置索引（从1开始）。
     * <p>默认值为1，表示第一页的起始位置。</p>
     */
    private Integer startIndex = 1;

    /**
     * 当前页在总结果集中的结束位置索引。
     * <p>默认值为0，表示尚未计算或无数据。</p>
     */
    private Integer endIndex = 0;

    /**
     * 当前页的数据结果列表。
     * <p>默认为空列表，避免 null 判断。</p>
     */
    private List<T> result = Collections.emptyList();

    /**
     * 无参构造方法。
     */
    public PageResponse() {
    }

    /**
     * 构造方法：仅设置分页参数（当前页和每页大小）。
     * <p>
     * 适用于分页参数校验和初始化场景，后续通过 setter 填充查询结果。
     * 当 currentPage ≤ 0 时默认为1，pageSize ≤ 0 时默认为10，
     * 超过 {@link PageRequest#MAX_PAGE_SIZE} 时截断为 200。
     * </p>
     *
     * @param currentPage 当前页码（从1开始），小于等于0时自动修正为1
     * @param pageSize    每页大小，小于等于0时自动修正为10，超过 200 时截断
     */
    public PageResponse(int currentPage, int pageSize) {
        this.currentPage = currentPage <= 0 ? 1 : currentPage;
        this.pageSize = normalizePageSize(pageSize);
    }

    /**
     * 构造方法：设置完整的分页响应数据。
     *
     * @param currentPage 当前页码
     * @param pageSize    每页大小，小于等于0时自动修正为10，超过 {@link PageRequest#MAX_PAGE_SIZE} 时截断为 200
     * @param totalSize   总记录数
     * @param totalPages  总页数
     * @param result      当前页的数据列表
     */
    public PageResponse(int currentPage, int pageSize, long totalSize, long totalPages, List<T> result) {
        this.currentPage = currentPage <= 0 ? 1 : currentPage;
        this.pageSize = normalizePageSize(pageSize);
        this.totalSize = totalSize;
        this.totalPages = totalPages;
        this.result = result == null ? Collections.emptyList() : result;
        fillIndexes();
    }

    /**
     * 按当前页数据填充 startIndex / endIndex（从 1 开始）。
     */
    public void fillIndexes() {
        int size = this.result == null ? 0 : this.result.size();
        if (size == 0) {
            this.startIndex = 0;
            this.endIndex = 0;
            return;
        }
        this.startIndex = (this.currentPage - 1) * this.pageSize + 1;
        this.endIndex = this.startIndex + size - 1;
    }

    /**
     * 设置每页大小。≤ 0 时修正为 10，超过 {@link PageRequest#MAX_PAGE_SIZE} 时截断为 200。
     *
     * @param pageSize 每页大小
     */
    public void setPageSize(int pageSize) {
        this.pageSize = normalizePageSize(pageSize);
    }

    private static int normalizePageSize(int pageSize) {
        if (pageSize <= 0) {
            return 10;
        }
        return Math.min(pageSize, PageRequest.MAX_PAGE_SIZE);
    }
}

