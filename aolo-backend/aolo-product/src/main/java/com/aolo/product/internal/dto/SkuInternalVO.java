package com.aolo.product.internal.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * Phase 3.4：商品域内部 API 返回的商品 SKU 信息（字段与交易域端口 DTO 对齐）。
 */
@Data
public class SkuInternalVO {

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
