package com.instancescale.template.mq.body;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 订单创建消息体。消费成功后把本地消息标为 COMPLETED。
 */
@Data
public class OrderCreatedMqBody {

    private String messageId;
    private String orderNo;
    private String userNo;
    private Long productId;
    private Integer quantity;
    private BigDecimal totalAmount;
    private String createTime;
}
