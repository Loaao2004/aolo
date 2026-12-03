package com.aolo.trade.order.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 支付渠道。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentChannelVO {

    private String code;
    private String name;
    private Boolean enabled;
}
