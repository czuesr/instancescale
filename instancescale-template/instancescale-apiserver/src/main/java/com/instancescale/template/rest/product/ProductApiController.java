package com.instancescale.template.rest.product;

import com.instancescale.model.api.response.ApiResult;
import com.instancescale.model.api.response.PageResponse;
import com.instancescale.ratelimit.annotation.RateLimit;
import com.instancescale.template.api.product.ProductApi;
import com.instancescale.template.dto.res.product.ProductResDTO;
import com.instancescale.template.service.api.product.ProductApiService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 商品管理 REST 控制器
 * <p>
 * 实现 ProductApi 接口，提供商品相关的 REST API。
 * 演示框架特性：业务指标埋点与分页查询
 * </p>
 *
 * @author instancescale-template
 */
@Tag(name = "商品管理", description = "商品查询、导出等接口")
@RestController
@RequestMapping("/api/product")
@RequiredArgsConstructor
public class ProductApiController implements ProductApi {

    private final ProductApiService productApiService;

    @Override
    @Operation(summary = "查询商品详情", description = "根据商品ID查询商品完整信息")
    @GetMapping("/get")
    @RateLimit(key = "'product-get:' + T(com.instancescale.common.web.ClientIps).current()", limit = 60, windowSeconds = 60, message = "查询过于频繁，请稍后再试")
    public ApiResult<ProductResDTO> get(@Parameter(description = "商品ID") @RequestParam Long id) {
        ProductResDTO product = productApiService.get(id);
        return ApiResult.success(product);
    }

    @Override
    @Operation(summary = "查询商品列表", description = "分页查询商品列表")
    @GetMapping("/list")
    @RateLimit(key = "'product-list:' + T(com.instancescale.common.web.ClientIps).current()", limit = 60, windowSeconds = 60, message = "查询过于频繁，请稍后再试")
    public ApiResult<PageResponse<ProductResDTO>> list(
            @Parameter(description = "当前页码") @RequestParam(defaultValue = "1") Integer currentPage,
            @Parameter(description = "每页大小") @RequestParam(defaultValue = "10") Integer pageSize,
            @Parameter(description = "商品名称") @RequestParam(required = false) String productName) {
        if (currentPage != null && currentPage < 1) {
            throw new com.instancescale.model.exception.InstanceScaleException(
                    com.instancescale.model.errorcode.BaseErrorCode.INVALID_PARAMETER, "页码必须大于0");
        }
        if (pageSize != null && pageSize < 1) {
            throw new com.instancescale.model.exception.InstanceScaleException(
                    com.instancescale.model.errorcode.BaseErrorCode.INVALID_PARAMETER, "每页至少1条");
        }
        if (pageSize != null && pageSize > 200) {
            throw new com.instancescale.model.exception.InstanceScaleException(
                    com.instancescale.model.errorcode.BaseErrorCode.INVALID_PARAMETER, "每页最多200条");
        }
        assertProductName(productName);
        PageResponse<ProductResDTO> page = productApiService.list(currentPage, pageSize, productName);
        return ApiResult.success(page);
    }

    /**
     * 导出商品列表。Excel 文件导出见企业扩展模块 instancescale-excel。
     */
    @Override
    @Operation(summary = "导出商品列表", description = "返回可导出的商品列表")
    @GetMapping("/export")
    @RateLimit(key = "'product-export:' + T(com.instancescale.common.web.ClientIps).current()", limit = 20, windowSeconds = 60, message = "导出过于频繁，请稍后再试")
    public ApiResult<List<ProductResDTO>> export(
            @Parameter(description = "商品名称") @RequestParam(required = false) String productName) {
        assertProductName(productName);
        return ApiResult.success(productApiService.export(productName));
    }

    private static void assertProductName(String productName) {
        if (productName != null && productName.length() > 256) {
            throw new com.instancescale.model.exception.InstanceScaleException(
                    com.instancescale.model.errorcode.BaseErrorCode.INVALID_PARAMETER, "商品名称不能超过256个字符");
        }
    }
}
