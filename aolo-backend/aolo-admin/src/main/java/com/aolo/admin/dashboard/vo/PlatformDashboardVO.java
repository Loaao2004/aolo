package com.aolo.admin.dashboard.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 平台数据看板。
 */
@Data
public class PlatformDashboardVO {

    private long merchantTotal;
    private long merchantApproved;
    private long merchantPending;
    private long merchantDisabled;

    private long productTotal;
    private long productOnSale;
    private long productPendingAudit;

    private long orderTotal;
    private long orderToday;
    private BigDecimal salesTotal;
    private BigDecimal salesToday;

    private long afterSalePending;

    private List<DailyStatVO> trend;
}
