package com.aolo.trade.fund.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 平台资金总览。
 */
@Data
public class PlatformFinanceOverviewVO {

    private Long pendingSettlementCount;

    private Long pendingWithdrawalCount;

    private BigDecimal monthCommissionIncome;

    private BigDecimal pendingCommissionAmount;

    private BigDecimal paidOutAmount;
}
