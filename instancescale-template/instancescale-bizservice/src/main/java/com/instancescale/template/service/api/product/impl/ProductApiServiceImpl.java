package com.instancescale.template.service.api.product.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.instancescale.model.api.request.PageRequest;
import com.instancescale.model.api.response.PageResponse;
import com.instancescale.model.errorcode.BaseErrorCode;
import com.instancescale.model.exception.InstanceScaleException;
import com.instancescale.monitor.annotation.Monitored;
import com.instancescale.template.dto.res.product.ProductResDTO;
import com.instancescale.template.enums.ProductStatusEnum;
import com.instancescale.template.persistence.dao.ProductDao;
import com.instancescale.template.persistence.po.ProductPo;
import com.instancescale.template.service.api.product.ProductApiService;
import com.instancescale.template.support.LikeQueries;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 商品服务实现
 * <p>
 * 演示框架核心特性：
 * 1. @Monitored 上报商品查询指标
 * 2. 分页查询走 MyBatis-Plus Page
 * 3. Job 定时任务 - 可配合定时任务实现定期数据同步
 * </p>
 *
 * @author instancescale-template
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductApiServiceImpl implements ProductApiService {

    private final ProductDao productDao;

    /**
     * 查询商品详情
     *
     * @param id 商品ID
     * @return 商品详情
     */
    @Override
    @Monitored("product.get")
    public ProductResDTO get(Long id) {
        if (id == null || id < 1) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "商品ID不合法");
        }
        ProductPo productPo = productDao.getById(id);
        if (productPo == null || !ProductStatusEnum.visible(productPo.getStatus())) {
            throw new InstanceScaleException(BaseErrorCode.RESOURCE_NOT_FOUND, "商品不存在");
        }
        return convertToResDTO(productPo);
    }

    /**
     * 查询商品列表（分页）
     * <p>
     * 页码与页大小会按 {@link PageRequest} 规范化，避免一次拉取过多数据。
     * </p>
     *
     * @param currentPage 当前页码
     * @param pageSize    每页大小
     * @param productName 商品名称（可选）
     * @return 分页商品列表
     */
    @Override
    public PageResponse<ProductResDTO> list(Integer currentPage, Integer pageSize, String productName) {
        // 构建查询条件
        LambdaQueryWrapper<ProductPo> wrapper = new LambdaQueryWrapper<>();
        wrapper.in(ProductPo::getStatus, ProductStatusEnum.ON_SHELF.getCode(), ProductStatusEnum.SOLD_OUT.getCode());
        applyProductName(wrapper, productName);
        wrapper.orderByDesc(ProductPo::getCreateTime);

        // 执行分页查询
        int pageNo = PageRequest.safeCurrentPage(currentPage);
        int size = PageRequest.safePageSize(pageSize);
        Page<ProductPo> page = new Page<>(pageNo, size);
        Page<ProductPo> result = (Page<ProductPo>) productDao.page(page, wrapper);

        // 转换为响应DTO
        List<ProductResDTO> list = result.getRecords().stream()
                .map(this::convertToResDTO)
                .collect(Collectors.toList());

        return new PageResponse<>(pageNo, size, result.getTotal(), result.getPages(), list);
    }

    /**
     * 导出商品列表。默认反应堆返回 JSON 列表；Excel 文件导出见 {@code instancescale-excel}。
     *
     * @param productName 商品名称（可选）
     * @return 商品列表
     */
    @Override
    public List<ProductResDTO> export(String productName) {
        log.debug("开始导出商品列表: productName={}", productName);

        // 构建查询条件（导出时不进行分页）
        LambdaQueryWrapper<ProductPo> wrapper = new LambdaQueryWrapper<>();
        wrapper.in(ProductPo::getStatus, ProductStatusEnum.ON_SHELF.getCode(), ProductStatusEnum.SOLD_OUT.getCode());
        applyProductName(wrapper, productName);
        wrapper.orderByAsc(ProductPo::getProductNo);
        wrapper.last("LIMIT " + PageRequest.MAX_PAGE_SIZE);

        List<ProductPo> list = productDao.list(wrapper);

        // 转换为响应DTO
        List<ProductResDTO> result = list.stream()
                .map(this::convertToResDTO)
                .collect(Collectors.toList());

        log.debug("商品列表导出完成: 数量={}", result.size());

        return result;
    }

    // ==================== 私有方法 ====================

    private static void applyProductName(LambdaQueryWrapper<ProductPo> wrapper, String productName) {
        if (productName == null || productName.isEmpty()) {
            return;
        }
        wrapper.apply("product_name LIKE {0} ESCAPE '\\'", "%" + LikeQueries.escape(productName) + "%");
    }

    /**
     * 将PO转换为响应DTO
     */
    private ProductResDTO convertToResDTO(ProductPo po) {
        ProductResDTO dto = new ProductResDTO();
        dto.setId(po.getId());
        dto.setProductNo(po.getProductNo());
        dto.setProductName(po.getProductName());
        dto.setCategory(po.getCategory());
        dto.setPrice(po.getPrice());
        dto.setStock(po.getStock());
        dto.setStatus(po.getStatus());
        dto.setStatusDesc(getStatusDesc(po.getStatus()));
        dto.setDescription(po.getDescription());
        dto.setCreateTime(po.getCreateTime());
        dto.setModifyTime(po.getModifyTime());
        return dto;
    }

    /**
     * 获取商品状态描述
     */
    private String getStatusDesc(Integer status) {
        if (status == null) {
            return "未知";
        }
        for (ProductStatusEnum value : ProductStatusEnum.values()) {
            if (value.getCode() == status) {
                return value.getDesc();
            }
        }
        return "未知";
    }
}
