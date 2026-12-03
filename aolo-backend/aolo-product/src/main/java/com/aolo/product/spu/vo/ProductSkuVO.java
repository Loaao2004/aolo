package com.aolo.product.spu.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

/**
 * SKU 返回对象。
 */
@Data
public class ProductSkuVO {

    private Long id;
    private String skuCode;
    private Map<String, String> specJson;
    private String specText;
    private BigDecimal price;
    private Integer stock;
    private Integer availableStock;
    private String status;
}
