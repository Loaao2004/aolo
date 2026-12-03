package com.aolo.product.spu.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 公开展示的商品卡片。
 */
@Data
public class ProductCardVO {

    private Long id;
    private String name;
    private String subtitle;
    private String mainImage;
    private BigDecimal minPrice;
    private BigDecimal maxPrice;
    private Long storeId;
    private String storeName;
    private LocalDateTime onSaleTime;
}
