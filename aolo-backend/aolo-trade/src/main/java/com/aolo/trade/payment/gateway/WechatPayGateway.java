package com.aolo.trade.payment.gateway;

import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import org.springframework.stereotype.Component;

/**
 * 微信支付占位实现：暂无商户号，不对外开通。
 */
@Component
public class WechatPayGateway implements PaymentGateway {

    public static final String CHANNEL = "WECHAT";

    @Override
    public String channel() {
        return CHANNEL;
    }

    @Override
    public boolean enabled() {
        return false;
    }

    @Override
    public PaymentCreateResult create(PaymentCreateCommand command) {
        throw new BizException(ErrorCode.BAD_REQUEST, "微信支付暂未开通");
    }

    @Override
    public PaymentQueryResult query(String paymentNo) {
        throw new BizException(ErrorCode.BAD_REQUEST, "微信支付暂未开通");
    }

    @Override
    public RefundResult refund(RefundCommand command) {
        throw new BizException(ErrorCode.BAD_REQUEST, "微信支付暂未开通");
    }
}
