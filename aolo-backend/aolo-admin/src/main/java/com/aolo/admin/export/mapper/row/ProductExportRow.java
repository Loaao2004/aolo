package com.aolo.admin.export.mapper.row;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商家商品导出行（Phase 3.4：商品域迁出后 BFF 只读查询）。
 */
@Data
public class ProductExportRow {

    private Long productId;
    private String name;
    private Long categoryId;
    private BigDecimal minPrice;
    private String saleStatus;
    private String auditStatus;
    private LocalDateTime updateTime;
}
