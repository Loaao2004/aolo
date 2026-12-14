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

    /** 一级/叶子分类名（平台审核列表展示用）。 */
    private String categoryName;

    private Long storeId;

    private String storeName;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 最近一次审核时间（待审为空）。 */
    private LocalDateTime auditTime;

    /** 最近一次审核备注/驳回原因。 */
    private String auditRemark;
}
