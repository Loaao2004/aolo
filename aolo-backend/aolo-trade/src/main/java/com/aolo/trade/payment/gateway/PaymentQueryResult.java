package com.aolo.trade.payment.gateway;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 渠道支付查询结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentQueryResult {

    private String tradeStatus;

    private String externalTradeNo;
}
