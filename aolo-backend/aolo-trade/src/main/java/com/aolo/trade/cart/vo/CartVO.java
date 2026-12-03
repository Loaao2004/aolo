package com.aolo.trade.cart.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 购物车汇总。
 */
@Data
public class CartVO {

    private List<CartStoreGroupVO> stores;
    private Integer itemCount = 0;
    private Integer totalQuantity = 0;
    private Integer checkedQuantity = 0;
    private BigDecimal checkedAmount = BigDecimal.ZERO;
    private Boolean allChecked = false;
}
