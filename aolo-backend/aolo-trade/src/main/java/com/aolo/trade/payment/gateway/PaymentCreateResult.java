package com.aolo.trade.payment.gateway;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 创建支付结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentCreateResult {

    private String paymentNo;

    private String channel;

    /** 收银台跳转地址，Mock 渠道为空。 */
    private String payUrl;
}
