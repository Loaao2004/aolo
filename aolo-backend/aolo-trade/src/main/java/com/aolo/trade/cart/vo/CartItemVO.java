package com.aolo.trade.cart.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 购物车商品项。
 */
@Data
public class CartItemVO {

    private Long id;
    private Long storeId;
    private Long productId;
    private Long skuId;
    private String productName;
    private String mainImage;
    private String skuCode;
    private Map<String, String> specJson;
    private String specText;
    private BigDecimal price;
    private Integer quantity;
    private Integer availableStock;
    private BigDecimal subtotal;
    private Boolean checked;
    private Boolean invalid;
    private String invalidReason;
}
