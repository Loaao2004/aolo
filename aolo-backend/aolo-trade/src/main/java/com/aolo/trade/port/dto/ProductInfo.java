package com.aolo.trade.port.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 交易域端口 DTO：商品 SPU 信息（由 product 域适配器映射）。
 */
@Data
public class ProductInfo {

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
