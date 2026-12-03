package com.aolo.product.spu.vo;

import lombok.Data;

/**
 * 商品详情中的店铺简要信息。
 */
@Data
public class StoreSimpleVO {

    private Long id;
    private String storeName;
    private String logo;
    private String description;
    private String status;
}
