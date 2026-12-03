package com.aolo.trade.cart.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 全选/取消全选参数。storeId 为空表示全部店铺。
 */
@Data
public class CartCheckedDTO {

    @NotNull(message = "请选择是否勾选")
    private Boolean checked;

    private Long storeId;
}
