package com.aolo.product.spu.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 商品详情。
 */
@Data
public class ProductDetailVO {

    private Long id;
    private Long storeId;
    private Long merchantId;
    private Long categoryId;
    private String name;
    private String subtitle;
    private String mainImage;
    private String detailHtml;
    private BigDecimal minPrice;
    private BigDecimal maxPrice;
    private String auditStatus;
    private String auditRemark;
    private LocalDateTime auditTime;
    private String saleStatus;
    private LocalDateTime onSaleTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private List<ProductImageVO> images;
    private List<ProductSkuVO> skus;
    private StoreSimpleVO store;
}
