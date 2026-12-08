package com.aolo.admin.dashboard.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 商家数据看板。
 */
@Data
public class MerchantDashboardVO {

    private long productTotal;
    private long productOnSale;
    private long productPendingAudit;

    private long orderToday;
    private long orderToShip;
    private long orderShipped;
    private long orderCompleted;
    private BigDecimal salesTotal;
    private BigDecimal salesToday;

    private long afterSalePending;

    private BigDecimal commissionTotal;
    private BigDecimal commissionSettled;

    private List<DailyStatVO> trend;
}
