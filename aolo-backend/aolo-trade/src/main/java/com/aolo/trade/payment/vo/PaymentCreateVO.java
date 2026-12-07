package com.aolo.trade.payment.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 创建支付结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentCreateVO {

    private String paymentNo;

    private String channel;

    private BigDecimal amount;

    /** 收银台跳转地址；Mock 渠道为空。 */
    private String payUrl;
}
