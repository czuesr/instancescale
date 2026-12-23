package com.instancescale.template.dto.req.order;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 订单创建请求 DTO
 * <p>
 * 用于订单创建接口的请求参数定义。
 * 支持参数校验（instancescale-parameterValid 模块）
 * </p>
 *
 * @author instancescale-template
 */
@Data
@Schema(description = "订单创建请求参数")
public class OrderCreateDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 商品ID
     */
    @NotNull(message = "商品ID不能为空")
    @Min(value = 1, message = "商品ID不合法")
    @Schema(description = "商品ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long productId;

    /**
     * 商品数量
     * <p>最小购买数量为1</p>
     */
    @NotNull(message = "购买数量不能为空")
    @Min(value = 1, message = "购买数量不能小于1")
    @Max(value = 99, message = "购买数量不能超过99")
    @Schema(description = "商品数量", requiredMode = Schema.RequiredMode.REQUIRED, minimum = "1", maximum = "99")
    private Integer quantity;

    /**
     * 收货地址
     */
    @NotBlank(message = "收货地址不能为空")
    @Size(max = 512, message = "收货地址不能超过512个字符")
    @Schema(description = "收货地址", requiredMode = Schema.RequiredMode.REQUIRED)
    private String address;

    /**
     * 备注信息（可选）
     */
    @Size(max = 200, message = "订单备注不能超过200个字符")
    @Schema(description = "订单备注")
    private String remark;
}
