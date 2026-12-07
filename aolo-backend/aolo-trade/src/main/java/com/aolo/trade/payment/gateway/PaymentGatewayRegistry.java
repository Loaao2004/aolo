package com.aolo.trade.payment.gateway;

import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 支付渠道网关注册表。
 */
@Component
public class PaymentGatewayRegistry {

    private final Map<String, PaymentGateway> gateways;

    public PaymentGatewayRegistry(List<PaymentGateway> gatewayList) {
        this.gateways = gatewayList.stream()
                .collect(Collectors.toMap(gateway -> gateway.channel().toUpperCase(), Function.identity()));
    }

    public PaymentGateway get(String channel) {
        PaymentGateway gateway = channel == null ? null : gateways.get(channel.toUpperCase());
        if (gateway == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不支持的支付渠道");
        }
        return gateway;
    }

    public boolean isEnabled(String channel) {
        PaymentGateway gateway = channel == null ? null : gateways.get(channel.toUpperCase());
        return gateway != null && gateway.enabled();
    }
}
