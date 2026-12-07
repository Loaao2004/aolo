package com.aolo.trade.payment.gateway;

import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import org.springframework.stereotype.Component;

/**
 * 模拟支付渠道：仅用于开发联调，收银台直接调用原有 Mock 支付接口。
 */
@Component
public class MockPaymentGateway implements PaymentGateway {

    public static final String CHANNEL = "MOCK";

    @Override
    public String channel() {
        return CHANNEL;
    }

    @Override
    public boolean enabled() {
        return true;
    }

    @Override
    public PaymentCreateResult create(PaymentCreateCommand command) {
        return new PaymentCreateResult(command.getPaymentNo(), CHANNEL, null);
    }

    @Override
    public PaymentQueryResult query(String paymentNo) {
        return new PaymentQueryResult("WAIT_BUYER_PAY", null);
    }

    @Override
    public RefundResult refund(RefundCommand command) {
        return RefundResult.success("MOCK-REFUND-" + command.getRefundNo());
    }
}
