package com.aolo.trade.cart.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 购物车数量统计。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CartCountVO {

    private Integer itemCount;

    private Integer totalQuantity;
}
