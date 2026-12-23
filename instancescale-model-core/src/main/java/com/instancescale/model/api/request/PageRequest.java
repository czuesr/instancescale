package com.instancescale.model.api.request;

import lombok.Data;

import java.io.Serializable;

/**
 * 分页请求参数基类。
 * <p>
 * 封装了分页查询所需的最基本参数：当前页码和每页大小。
 * 支持泛型，子类可扩展自定义查询条件。
 * </p>
 *
 * <p>使用示例：</p>
 * <pre>
 * // 直接使用
 * PageRequest&lt;UserDTO&gt; request = new PageRequest&lt;&gt;(1, 20);
 *
 * // 作为父类扩展
 * public class UserQueryRequest extends PageRequest&lt;UserDTO&gt; {
 *     private String username;
 * }
 * </pre>
 *
 * @param <T> 泛型参数，用于扩展场景
 * @author InstanceScale
 */
@Data
public class PageRequest<T> implements Serializable {

    /**
     * 当前页码，从1开始计数。
     * <p>当值 ≤ 0 时自动修正为1，超过 Integer.MAX_VALUE 时截断。</p>
     */
    private Integer currentPage;

    /**
     * 每页显示的记录数量。
     * <p>HTTP 接口对小于 1 或大于 {@link #MAX_PAGE_SIZE} 的值返回 400；内部规范化仍把非正数回落到 10。</p>
     */
    private Integer pageSize;

    /**
     * 每页大小上限，防止一次拉取过多数据。
     */
    public static final int MAX_PAGE_SIZE = 200;

    /**
     * 规范化当前页码。空值或非正数回落到 1。
     */
    public static int safeCurrentPage(Integer currentPage) {
        return currentPage == null || currentPage <= 0 ? 1 : currentPage;
    }

    /**
     * 规范化每页大小。空值或非正数回落到 10，超过上限截断为 {@link #MAX_PAGE_SIZE}。
     */
    public static int safePageSize(Integer pageSize) {
        Integer normalized = normalizePageSize(pageSize == null ? 10 : pageSize);
        return normalized == null ? 10 : normalized;
    }

    /**
     * 无参构造方法。
     */
    public PageRequest() {
    }

    /**
     * 构造方法：设置当前页码和每页大小。
     * <p>
     * 包含参数边界校验：
     * - currentPage ≤ 0 时修正为 1
     * - pageSize ≤ 0 时修正为 10（默认值）
     * - pageSize 超过 {@link #MAX_PAGE_SIZE} 时截断为 200
     * </p>
     *
     * @param currentPage 当前页码（从1开始）
     * @param pageSize    每页大小
     */
    public PageRequest(int currentPage, int pageSize) {
        this.currentPage = currentPage <= 0 ? 1 : currentPage;
        this.pageSize = normalizePageSize(pageSize);
    }

    /**
     * 设置每页大小。≤ 0 时修正为 10，超过 {@link #MAX_PAGE_SIZE} 时截断为 200。
     *
     * @param pageSize 每页大小，null 表示未设置
     */
    public void setPageSize(Integer pageSize) {
        this.pageSize = normalizePageSize(pageSize);
    }

    /**
     * 将每页大小限制在 (0, {@link #MAX_PAGE_SIZE}]，非法非正值回落到 10。
     *
     * @param pageSize 原始每页大小
     * @return 规范化后的每页大小；入参为 null 时返回 null
     */
    private static Integer normalizePageSize(Integer pageSize) {
        if (pageSize == null) {
            return null;
        }
        if (pageSize <= 0) {
            return 10;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }
}