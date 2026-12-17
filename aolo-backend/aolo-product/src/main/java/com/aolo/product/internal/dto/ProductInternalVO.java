package com.aolo.product.internal.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Phase 3.4：商品域内部 API 返回的商品 SPU 信息（字段与交易域端口 DTO 对齐）。
 */
@Data
public class ProductInternalVO {

    private Long id;
    private Long storeId;
    private Long merchantId;
    private Long categoryId;
    private String name;
    private String subtitle;
    private String mainImage;
    private BigDecimal minPrice;
    private BigDecimal maxPrice;
    private String auditStatus;
    private String saleStatus;
    private LocalDateTime onSaleTime;
}
