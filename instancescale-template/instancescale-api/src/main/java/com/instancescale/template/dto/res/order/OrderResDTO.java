package com.instancescale.template.dto.res.order;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * 订单响应 DTO
 * <p>
 * 用于订单详情、列表查询的响应数据。
 * 包含订单基本信息、金额、状态等。
 * </p>
 *
 * @author instancescale-template
 */
@Data
@Schema(description = "订单响应参数")
public class OrderResDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 订单ID
     */
    @Schema(description = "订单ID")
    private Long id;

    /**
     * 订单编号（业务唯一标识）
     */
    @Schema(description = "订单编号")
    private String orderNo;

    /**
     * 用户编号
     */
    @Schema(description = "用户编号")
    private String userNo;

    /**
     * 商品ID
     */
    @Schema(description = "商品ID")
    private Long productId;

    /**
     * 商品名称
     */
    @Schema(description = "商品名称")
    private String productName;

    /**
     * 商品单价
     */
    @Schema(description = "商品单价")
    private BigDecimal unitPrice;

    /**
     * 购买数量
     */
    @Schema(description = "购买数量")
    private Integer quantity;

    /**
     * 订单总金额
     */
    @Schema(description = "订单总金额")
    private BigDecimal totalAmount;

    /**
     * 订单状态: 1-待支付 2-已支付 3-已发货 4-已完成 5-已取消
     */
    @Schema(description = "订单状态: 1-待支付 2-已支付 3-已发货 4-已完成 5-已取消")
    private Integer status;

    /**
     * 状态描述
     */
    @Schema(description = "状态描述")
    private String statusDesc;

    /**
     * 收货地址
     */
    @Schema(description = "收货地址")
    private String address;

    /**
     * 备注信息
     */
    @Schema(description = "订单备注")
    private String remark;

    /**
     * 创建时间
     */
    @Schema(description = "创建时间")
    private OffsetDateTime createTime;

    /**
     * 修改时间
     */
    @Schema(description = "修改时间")
    private OffsetDateTime modifyTime;

    @Schema(description = "支付时间")
    private OffsetDateTime payTime;

    @Schema(description = "发货时间")
    private OffsetDateTime deliverTime;

    @Schema(description = "完成时间")
    private OffsetDateTime completeTime;
}
