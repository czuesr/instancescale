package com.instancescale.template.service.api.product;

import com.instancescale.model.api.response.PageResponse;
import com.instancescale.template.dto.res.product.ProductResDTO;

import java.util.List;

/**
 * 商品服务接口
 * <p>
 * 定义商品查询、导出等核心能力。
 * 演示框架特性：Excel 导出（EasyExcel）、数据权限（DataScope）、定时任务（Job）
 * </p>
 *
 * @author instancescale-template
 */
public interface ProductApiService {

    /**
     * 根据ID查询商品详情
     *
     * @param id 商品ID
     * @return 商品详情
     */
    ProductResDTO get(Long id);

    /**
     * 查询商品列表（分页）
     * <p>
     * 支持数据权限过滤（DataScope）：
     * - 管理员可查看所有商品
     * - 普通用户仅可查看授权范围内的商品
     * </p>
     *
     * @param currentPage 当前页码
     * @param pageSize    每页大小
     * @param productName 商品名称（可选）
     * @return 分页商品列表
     */
    PageResponse<ProductResDTO> list(Integer currentPage, Integer pageSize, String productName);

    /**
     * 导出商品列表（Excel）
     * <p>
     * 演示 EasyExcel 导出功能：
     * - 返回商品列表，由 Controller 层处理 Excel 文件生成
     * - 支持大数据量导出
     * </p>
     *
     * @param productName 商品名称（可选）
     * @return 商品列表
     */
    List<ProductResDTO> export(String productName);
}
