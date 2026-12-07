package com.aolo.trade.payment.gateway;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 创建支付命令。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentCreateCommand {

    private String paymentNo;

    private String orderNo;

    private String subject;

    private BigDecimal amount;
}
