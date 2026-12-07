package com.aolo.trade.payment.gateway;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 渠道退款命令。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RefundCommand {

    private String paymentNo;

    private String externalTradeNo;

    /** 渠道退款请求号，作为幂等键。 */
    private String refundNo;

    private BigDecimal amount;

    private String reason;
}
