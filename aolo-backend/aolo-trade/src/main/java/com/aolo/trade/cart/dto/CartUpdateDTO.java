package com.aolo.trade.cart.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * 修改购物车项参数。quantity 和 checked 至少传一个。
 */
@Data
public class CartUpdateDTO {

    @Min(value = 1, message = "数量不能小于 1")
    @Max(value = 99, message = "数量不能超过 99")
    private Integer quantity;

    private Boolean checked;
}
