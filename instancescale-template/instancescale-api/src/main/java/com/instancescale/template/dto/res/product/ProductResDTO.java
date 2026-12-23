package com.instancescale.template.dto.res.product;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * 商品响应 DTO
 * <p>
 * 用于商品详情、列表查询与 CSV 导出。Excel 导出属于企业扩展模块 {@code instancescale-excel}。
 * </p>
 *
 * @author instancescale-template
 */
@Data
@Schema(description = "商品响应参数")
public class ProductResDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "商品ID")
    private Long id;

    @Schema(description = "商品编号")
    private String productNo;

    @Schema(description = "商品名称")
    private String productName;

    @Schema(description = "商品分类")
    private String category;

    @Schema(description = "商品价格")
    private BigDecimal price;

    @Schema(description = "库存数量")
    private Integer stock;

    @Schema(description = "商品状态: 1-上架 2-下架 3-售罄")
    private Integer status;

    @Schema(description = "状态描述")
    private String statusDesc;

    @Schema(description = "商品描述")
    private String description;

    @Schema(description = "创建时间")
    private OffsetDateTime createTime;

    @Schema(description = "修改时间")
    private OffsetDateTime modifyTime;
}
