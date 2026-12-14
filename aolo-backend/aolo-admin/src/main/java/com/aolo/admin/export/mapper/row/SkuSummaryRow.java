package com.aolo.admin.export.mapper.row;

import lombok.Data;

/**
 * 商品 SKU 汇总行。
 */
@Data
public class SkuSummaryRow {

    private Long productId;
    private Long skuCount;
    private Long stock;
}
