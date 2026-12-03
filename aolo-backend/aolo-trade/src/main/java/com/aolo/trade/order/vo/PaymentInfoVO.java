package com.aolo.trade.order.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 订单支付信息。
 */
@Data
public class PaymentInfoVO {

    private String orderNo;
    private BigDecimal amount;
    private LocalDateTime expireTime;
    private String status;
    private List<PaymentChannelVO> channels;
}
