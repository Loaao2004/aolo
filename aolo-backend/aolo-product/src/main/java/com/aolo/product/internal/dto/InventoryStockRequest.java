package com.aolo.product.internal.dto;

import lombok.Data;

/**
 * Phase 3.4：库存原子操作请求（预占/释放/确认/回补）。
 */
@Data
public class InventoryStockRequest {

    private Long skuId;
    private Integer quantity;
}
