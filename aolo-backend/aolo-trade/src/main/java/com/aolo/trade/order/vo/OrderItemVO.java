package com.aolo.trade.order.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 订单项快照。
 */
@Data
public class OrderItemVO {

    private Long id;
    private Long productId;
    private Long skuId;
    private String productName;
    private String skuSpec;
    private String productImage;
    private BigDecimal price;
    private Integer quantity;
    private BigDecimal totalAmount;
}
