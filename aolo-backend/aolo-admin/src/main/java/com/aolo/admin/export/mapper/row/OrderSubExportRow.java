package com.aolo.admin.export.mapper.row;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商家订单导出行（Phase 3.5：交易域迁出后 BFF 只读查询）。
 */
@Data
public class OrderSubExportRow {

    private Long id;
    private String subOrderNo;
    private String orderNo;
    private String receiverName;
    private BigDecimal payAmount;
    private String status;
    private LocalDateTime createTime;
}
