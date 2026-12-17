package com.aolo.admin.export.mapper.row;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商家售后导出行（Phase 3.5：交易域迁出后 BFF 只读查询）。
 */
@Data
public class AfterSaleExportRow {

    private String afterSaleNo;
    private String type;
    private String status;
    private String orderNo;
    private String subOrderNo;
    private Long subOrderId;
    private BigDecimal refundAmount;
    private String reason;
    private LocalDateTime createTime;
}
