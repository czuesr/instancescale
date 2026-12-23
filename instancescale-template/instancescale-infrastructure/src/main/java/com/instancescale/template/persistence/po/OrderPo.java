package com.instancescale.template.persistence.po;

import com.baomidou.mybatisplus.annotation.TableName;
import com.instancescale.model.po.impl.BasePo;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * 订单持久化对象（PO）
 * <p>
 * 继承 BasePo 获得基础字段支持：
 * - 审计字段：create_user_no, create_time, modify_user_no, modify_time
 * - 乐观锁：version
 * - 逻辑删除：deleted
 * </p>
 * <p>
 * 数据库表：template_order
 * </p>
 *
 * @author instancescale-template
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("template_order")
public class OrderPo extends BasePo {

    /**
     * 订单编号（业务唯一标识）
     */
    private String orderNo;

    /**
     * 用户编号
     */
    private String userNo;

    /**
     * 商品ID
     */
    private Long productId;

    /**
     * 商品名称（冗余字段，便于查询）
     */
    private String productName;

    /**
     * 商品单价
     */
    private BigDecimal unitPrice;

    /**
     * 购买数量
     */
    private Integer quantity;

    /**
     * 订单总金额
     */
    private BigDecimal totalAmount;

    /**
     * 订单状态: 1-待支付 2-已支付 3-已发货 4-已完成 5-已取消
     */
    private Integer status;

    /**
     * 收货地址
     */
    private String address;

    /**
     * 备注信息
     */
    private String remark;

    /**
     * 支付时间
     */
    private OffsetDateTime payTime;

    /**
     * 发货时间
     */
    private OffsetDateTime deliverTime;

    /**
     * 完成时间
     */
    private OffsetDateTime completeTime;
}
