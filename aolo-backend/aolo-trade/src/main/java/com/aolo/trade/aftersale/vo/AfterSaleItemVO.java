package com.aolo.trade.aftersale.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 售后商品明细。
 */
@Data
public class AfterSaleItemVO {

    private Long orderItemId;

    private Long skuId;

    private String productName;

    private String skuSpec;

    private String productImage;

    private BigDecimal price;

    private Integer quantity;

    private BigDecimal refundAmount;
}
