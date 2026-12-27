package com.instancescale.template.payment;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 模板支付配置。默认通道是 {@code mock}，接入真实支付时改成对应通道名。
 */
@Data
@Component
@ConfigurationProperties(prefix = "instancescale.template.payment")
public class PaymentProperties {

    /**
     * 请求未指定通道时使用的默认通道。
     */
    private String defaultChannel = MockPaymentChannel.NAME;
}
