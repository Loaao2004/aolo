package com.aolo.admin.export.mapper.row;

import lombok.Data;

/**
 * 订单项导出摘要行（Phase 3.5：BFF 只读查询）。
 */
@Data
public class OrderItemBriefRow {

    private Long orderSubId;
    private String productName;
    private String skuSpec;
    private Integer quantity;
}
