package com.aolo.trade.order.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Mock 支付结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderPayVO {

    private String paymentNo;

    private LocalDateTime payTime;
}
