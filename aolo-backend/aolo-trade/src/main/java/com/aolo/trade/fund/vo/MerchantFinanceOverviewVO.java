package com.aolo.trade.fund.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 商家资金总览。
 */
@Data
public class MerchantFinanceOverviewVO {

    private BigDecimal availableAmount;

    private BigDecimal frozenAmount;

    private BigDecimal pendingSettlementAmount;

    private BigDecimal totalIncome;

    private BigDecimal totalWithdrawn;

    private BigDecimal monthIncome;
}
