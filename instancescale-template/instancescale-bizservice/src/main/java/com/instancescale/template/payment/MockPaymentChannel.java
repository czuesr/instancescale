package com.instancescale.template.payment;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;

/**
 * 本地演示通道。不访问外部支付，也不需要商户号。
 * 金额合法时直接成功，方便把下单到支付的业务链路跑通。
 */
@Component
public class MockPaymentChannel implements PaymentChannel {

    public static final String NAME = "mock";

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public PaymentResult charge(PaymentCharge charge) {
        if (charge == null || !StringUtils.hasText(charge.orderNo())) {
            return PaymentResult.fail(NAME, "订单号不能为空");
        }
        if (charge.amount() == null || charge.amount().compareTo(BigDecimal.ZERO) <= 0) {
            return PaymentResult.fail(NAME, "支付金额必须大于 0");
        }
        return PaymentResult.ok(NAME, "MOCK-" + charge.orderNo());
    }
}
