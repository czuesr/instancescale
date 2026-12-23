package com.instancescale.template.api.product;

import com.instancescale.model.api.response.ApiResult;
import com.instancescale.model.api.response.PageResponse;
import com.instancescale.template.dto.res.product.ProductResDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 商品管理 API 接口定义
 * <p>
 * 本接口定义商品查询、导出等核心能力。
 * 演示框架特性：业务指标埋点与分页查询
 * </p>
 *
 * @author instancescale-template
 */
@Tag(name = "商品管理", description = "商品查询、导出等接口")
public interface ProductApi {

    /**
     * 根据ID查询商品详情
     *
     * @param id 商品ID
     * @return 商品详情
     */
    @Operation(summary = "查询商品详情", description = "根据商品ID查询商品完整信息")
    @GetMapping("/get")
    ApiResult<ProductResDTO> get(@Parameter(description = "商品ID") @RequestParam Long id);

    /**
     * 查询商品列表（分页）
     * <p>
     * 仅返回上架商品。页大小上限 200。
     * </p>
     *
     * @param currentPage 当前页码
     * @param pageSize    每页大小
     * @param productName 商品名称（可选筛选）
     * @return 分页商品列表
     */
    @Operation(summary = "查询商品列表", description = "分页查询上架商品")
    @GetMapping("/list")
    ApiResult<PageResponse<ProductResDTO>> list(
            @Parameter(description = "当前页码") @RequestParam(defaultValue = "1") Integer currentPage,
            @Parameter(description = "每页大小") @RequestParam(defaultValue = "10") Integer pageSize,
            @Parameter(description = "商品名称") @RequestParam(required = false) String productName);

    /**
     * 导出商品列表。
     * <p>
     * 返回可导出数据。Excel 文件写出属于企业扩展模块 instancescale-excel。
     * </p>
     *
     * @param productName 商品名称（可选筛选）
     * @return 商品列表（用于 Excel 导出）
     */
    @Operation(summary = "导出商品列表", description = "返回上架商品列表，最多 200 条")
    @GetMapping("/export")
    ApiResult<List<ProductResDTO>> export(
            @Parameter(description = "商品名称") @RequestParam(required = false) String productName);
}
