package com.aolo.admin.export.mapper.row;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 商家对账单导出行（Phase 3.5：交易域迁出后 BFF 只读查询）。
 */
@Data
public class SettlementExportRow {

    private String billNo;
    private LocalDate periodStart;
    private LocalDate periodEnd;
    private String billStatus;
    private String orderSubNo;
    private BigDecimal orderAmount;
    private BigDecimal commissionAmount;
    private BigDecimal settlementAmount;
}
