package com.aolo.client.product.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商品服务内部 API 返回的商品 SPU 信息。
 */
@Data
public class ProductDto {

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
