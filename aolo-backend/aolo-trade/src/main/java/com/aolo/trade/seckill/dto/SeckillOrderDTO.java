package com.aolo.trade.seckill.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 买家秒杀下单。
 */
@Data
public class SeckillOrderDTO {

    /** 不传时使用默认收货地址。 */
    private Long addressId;

    @NotNull(message = "购买数量不能为空")
    @Min(value = 1, message = "购买数量至少为 1")
    @Max(value = 99, message = "购买数量不能超过 99")
    private Integer quantity;

    @NotBlank(message = "requestId 不能为空")
    @Size(max = 64, message = "requestId 不能超过 64 位")
    private String requestId;

    @Size(max = 200, message = "备注不能超过 200 位")
    private String remark;
}
