package com.aolo.product.spu.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商家/平台商品列表项。
 */
@Data
public class ProductMerchantVO {

    private Long id;
    private String name;
    private String subtitle;
    private String mainImage;
    private BigDecimal minPrice;
    private BigDecimal maxPrice;
    private String auditStatus;
    private String saleStatus;
    private Long categoryId;
    private Long storeId;
    private String storeName;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
