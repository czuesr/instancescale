package com.instancescale.template.payment;

import com.instancescale.model.exception.InstanceScaleException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentGatewayTest {

    @Test
    void defaultChannelIsMockAndSucceeds() {
        PaymentGateway gateway = gateway("mock");

        PaymentResult result = gateway.charge(new PaymentCharge(
                "ORD1", "U1", new BigDecimal("12.50"), null));

        assertThat(result.success()).isTrue();
        assertThat(result.channel()).isEqualTo("mock");
        assertThat(result.tradeNo()).isEqualTo("MOCK-ORD1");
    }

    @Test
    void unknownChannelIsRejected() {
        PaymentGateway gateway = gateway("mock");

        assertThatThrownBy(() -> gateway.charge(new PaymentCharge(
                "ORD1", "U1", new BigDecimal("1.00"), "wechat")))
                .isInstanceOf(InstanceScaleException.class)
                .hasMessageContaining("不支持的支付通道");
    }

    @Test
    void mockRejectsNonPositiveAmount() {
        PaymentGateway gateway = gateway("mock");

        assertThatThrownBy(() -> gateway.charge(new PaymentCharge(
                "ORD1", "U1", BigDecimal.ZERO, "mock")))
                .isInstanceOf(InstanceScaleException.class)
                .hasMessageContaining("支付金额必须大于 0");
    }

    @Test
    void explicitChannelSelectsRegisteredImplementation() {
        PaymentChannel failing = new PaymentChannel() {
            @Override
            public String name() {
                return "stub";
            }

            @Override
            public PaymentResult charge(PaymentCharge charge) {
                return PaymentResult.fail("stub", "通道拒绝");
            }
        };
        PaymentProperties properties = new PaymentProperties();
        properties.setDefaultChannel("mock");
        PaymentGateway gateway = new PaymentGateway(properties, List.of(new MockPaymentChannel(), failing));

        assertThatThrownBy(() -> gateway.charge(new PaymentCharge(
                "ORD1", "U1", new BigDecimal("1.00"), "STUB")))
                .isInstanceOf(InstanceScaleException.class)
                .hasMessageContaining("通道拒绝");
    }

    private static PaymentGateway gateway(String defaultChannel) {
        PaymentProperties properties = new PaymentProperties();
        properties.setDefaultChannel(defaultChannel);
        return new PaymentGateway(properties, List.of(new MockPaymentChannel()));
    }
}
