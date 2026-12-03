package com.aolo.trade.cart.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 按店铺分组的购物车。
 */
@Data
public class CartStoreGroupVO {

    private Long storeId;
    private String storeName;
    private String storeStatus;
    private List<CartItemVO> items = new ArrayList<>();
    private BigDecimal checkedAmount = BigDecimal.ZERO;
    private Boolean allChecked = false;
}
