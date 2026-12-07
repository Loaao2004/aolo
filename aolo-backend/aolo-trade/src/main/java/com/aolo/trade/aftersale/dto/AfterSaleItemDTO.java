package com.aolo.trade.aftersale.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 申请售后的商品项。
 */
@Data
public class AfterSaleItemDTO {

    @NotNull(message = "订单项不能为空")
    private Long orderItemId;

    @NotNull(message = "退货数量不能为空")
    @Min(value = 1, message = "退货数量不能小于 1")
    private Integer quantity;
}
