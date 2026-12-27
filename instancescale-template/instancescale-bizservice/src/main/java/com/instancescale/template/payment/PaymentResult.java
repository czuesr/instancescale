package com.instancescale.template.payment;

/**
 * 支付通道返回结果。只有 {@code success=true} 时订单才能进入已支付。
 */
public record PaymentResult(
        boolean success,
        String channel,
        String tradeNo,
        String message
) {
    public static PaymentResult ok(String channel, String tradeNo) {
        return new PaymentResult(true, channel, tradeNo, "ok");
    }

    public static PaymentResult fail(String channel, String message) {
        return new PaymentResult(false, channel, null, message);
    }
}
