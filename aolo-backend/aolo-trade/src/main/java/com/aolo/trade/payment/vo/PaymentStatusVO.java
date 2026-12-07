package com.aolo.trade.payment.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 支付状态（收银台轮询）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentStatusVO {

    private String orderNo;

    private String paymentNo;

    /** UNPAID / PAID / CANCELLED / FAILED */
    private String status;

    private LocalDateTime payTime;
}
