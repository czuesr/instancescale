package com.instancescale.template.dto.req.order;

import com.instancescale.model.api.request.PageRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 订单查询请求 DTO
 * <p>
 * 继承 PageRequest 实现分页查询参数。
 * 支持按订单状态、订单编号筛选。列表只返回当前登录用户自己的订单。
 * </p>
 *
 * @author instancescale-template
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "订单查询请求参数")
public class OrderQueryDTO extends PageRequest {

    private static final long serialVersionUID = 1L;

    /**
     * 订单状态（可选）
     */
    @Schema(description = "订单状态: 1-待支付 2-已支付 3-已发货 4-已完成 5-已取消")
    private Integer status;

    /**
     * 订单编号（可选，模糊查询）
     */
    @Schema(description = "订单编号")
    private String orderNo;
}
