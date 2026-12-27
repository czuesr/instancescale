package com.instancescale.template.payment;

/**
 * 支付通道。新增微信、支付宝等实现时注册为 Spring Bean 即可，
 * {@link PaymentGateway} 按 {@link #name()} 选择。
 */
public interface PaymentChannel {

    /**
     * 通道名，例如 {@code mock}。大小写不敏感。
     */
    String name();

    /**
     * 执行扣款。失败时返回 {@code success=false}，不要直接改订单状态。
     */
    PaymentResult charge(PaymentCharge charge);
}
