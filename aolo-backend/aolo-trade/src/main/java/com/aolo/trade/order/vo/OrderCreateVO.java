package com.aolo.trade.order.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 下单结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderCreateVO {

    private String orderNo;

    private BigDecimal payAmount;

    private LocalDateTime expireTime;
}
