package com.aolo.product.category.vo;

import lombok.Data;

/**
 * 分类下的商品样例。
 */
@Data
public class CategorySampleProductVO {

    private Long productId;

    private String productName;

    private String mainImage;

    private Long storeId;

    private String storeName;

    private Long merchantId;

    private String merchantName;
}
