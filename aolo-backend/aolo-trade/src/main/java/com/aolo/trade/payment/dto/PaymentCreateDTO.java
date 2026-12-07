package com.aolo.trade.payment.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 创建支付请求。
 */
@Data
public class PaymentCreateDTO {

    @NotBlank(message = "支付渠道不能为空")
    private String channel;
}
