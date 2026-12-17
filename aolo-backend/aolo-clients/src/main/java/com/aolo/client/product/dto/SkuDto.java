package com.aolo.client.product.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 商品服务内部 API 返回的商品 SKU 信息。
 */
@Data
public class SkuDto {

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
