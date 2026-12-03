package com.aolo.trade.cart.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 结算预览按店铺分组。
 */
@Data
public class CheckoutStoreGroupVO {

    private Long storeId;
    private String storeName;
    private List<CartItemVO> items = new ArrayList<>();
    private BigDecimal totalAmount = BigDecimal.ZERO;
    private BigDecimal shippingFee = BigDecimal.ZERO;
    private BigDecimal payAmount = BigDecimal.ZERO;
}
