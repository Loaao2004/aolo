package com.aolo.trade.port.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 交易域端口 DTO：商品 SKU 信息（由 product 域适配器映射）。
 */
@Data
public class SkuInfo {

    private Long id;
    private Long productId;
    private String skuCode;
    private String specJson;
    private String specText;
    private BigDecimal price;
    private Integer stock;
    private Integer lockedStock;
    private String status;
}
