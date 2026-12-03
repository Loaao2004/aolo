package com.aolo.product.spu.vo;

import lombok.Data;

/**
 * 商品图片返回对象。
 */
@Data
public class ProductImageVO {

    private String url;
    private String objectKey;
    private String storageType;
    private Integer sort;
}
