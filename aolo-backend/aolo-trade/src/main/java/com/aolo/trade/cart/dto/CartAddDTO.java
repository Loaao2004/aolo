package com.aolo.trade.cart.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 加入购物车参数。
 */
@Data
public class CartAddDTO {

    @NotNull(message = "请选择 SKU")
    private Long skuId;

    @NotNull(message = "数量不能为空")
    @Min(value = 1, message = "数量不能小于 1")
    @Max(value = 99, message = "数量不能超过 99")
    private Integer quantity;
}
