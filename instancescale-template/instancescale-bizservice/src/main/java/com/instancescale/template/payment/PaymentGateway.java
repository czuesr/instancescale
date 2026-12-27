package com.instancescale.template.payment;

import com.instancescale.model.errorcode.BaseErrorCode;
import com.instancescale.model.exception.InstanceScaleException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 支付入口。按通道名分发到 {@link PaymentChannel}，请求没带通道时走默认 mock。
 */
@Slf4j
@Component
public class PaymentGateway {

    private final PaymentProperties properties;
    private final Map<String, PaymentChannel> channels = new LinkedHashMap<>();

    public PaymentGateway(PaymentProperties properties, List<PaymentChannel> channels) {
        this.properties = properties;
        if (channels != null) {
            for (PaymentChannel channel : channels) {
                if (channel == null || !StringUtils.hasText(channel.name())) {
                    continue;
                }
                this.channels.put(normalize(channel.name()), channel);
            }
        }
    }

    public PaymentResult charge(PaymentCharge charge) {
        String channelName = resolveChannel(charge == null ? null : charge.channel());
        PaymentChannel channel = channels.get(channelName);
        if (channel == null) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "不支持的支付通道: " + channelName);
        }
        PaymentCharge request = charge == null ? null : new PaymentCharge(
                charge.orderNo(), charge.userNo(), charge.amount(), channelName);
        PaymentResult result = channel.charge(request);
        if (result == null || !result.success()) {
            String message = result == null || !StringUtils.hasText(result.message())
                    ? "支付失败"
                    : result.message();
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, message);
        }
        log.info("支付成功: channel={}, orderNo={}, tradeNo={}", channelName, charge.orderNo(), result.tradeNo());
        return result;
    }

    private String resolveChannel(String requested) {
        if (StringUtils.hasText(requested)) {
            return normalize(requested);
        }
        String fallback = properties == null ? null : properties.getDefaultChannel();
        if (!StringUtils.hasText(fallback)) {
            return MockPaymentChannel.NAME;
        }
        return normalize(fallback);
    }

    private static String normalize(String channel) {
        return channel.trim().toLowerCase(Locale.ROOT);
    }
}
