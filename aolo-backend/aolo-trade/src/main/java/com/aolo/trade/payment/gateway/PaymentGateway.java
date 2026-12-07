package com.aolo.trade.payment.gateway;

import java.util.Map;

/**
 * 支付渠道网关抽象。
 */
public interface PaymentGateway {

    /**
     * 渠道编码：MOCK / ALIPAY / WECHAT。
     */
    String channel();

    /**
     * 渠道是否可用。
     */
    boolean enabled();

    /**
     * 创建支付并返回收银台地址。
     */
    PaymentCreateResult create(PaymentCreateCommand command);

    /**
     * 主动查询渠道支付状态。
     */
    PaymentQueryResult query(String paymentNo);

    /**
     * 发起渠道退款；按 refundNo 幂等。
     */
    default RefundResult refund(RefundCommand command) {
        return RefundResult.failure("当前渠道不支持退款");
    }

    /**
     * 校验收到的异步通知（签名、应用身份等）。
     */
    default boolean verifyNotify(Map<String, String> params) {
        return false;
    }
}
