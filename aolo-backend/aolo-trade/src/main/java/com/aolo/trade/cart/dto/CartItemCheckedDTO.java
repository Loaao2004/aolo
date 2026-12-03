package com.aolo.trade.cart.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 单个购物车项勾选参数。
 */
@Data
public class CartItemCheckedDTO {

    @NotNull(message = "请选择是否勾选")
    private Boolean checked;
}
