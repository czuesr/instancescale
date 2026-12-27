package com.instancescale.template.payment;

import java.math.BigDecimal;

/**
 * 一次支付请求。通道实现只处理扣款，不改订单状态。
 */
public record PaymentCharge(
        String orderNo,
        String userNo,
        BigDecimal amount,
        String channel
) {
}
