package com.aolo.trade.fund.service;

import com.aolo.trade.fund.entity.MerchantAccount;
import com.aolo.trade.fund.mapper.FundQueryMapper;
import com.aolo.trade.fund.mapper.MerchantWalletLogMapper;
import com.aolo.trade.fund.mapper.SettlementBillMapper;
import com.aolo.trade.fund.mapper.WithdrawalApplyMapper;
import com.aolo.trade.fund.entity.SettlementBill;
import com.aolo.trade.fund.entity.WithdrawalApply;
import com.aolo.trade.fund.vo.MerchantFinanceOverviewVO;
import com.aolo.trade.fund.vo.PlatformFinanceOverviewVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 资金总览聚合。
 */
@Service
public class FinanceOverviewService {

    private final FundAccountService fundAccountService;
    private final FundQueryMapper fundQueryMapper;
    private final MerchantWalletLogMapper walletLogMapper;
    private final SettlementBillMapper billMapper;
    private final WithdrawalApplyMapper withdrawalApplyMapper;

    public FinanceOverviewService(FundAccountService fundAccountService,
                                  FundQueryMapper fundQueryMapper,
                                  MerchantWalletLogMapper walletLogMapper,
                                  SettlementBillMapper billMapper,
                                  WithdrawalApplyMapper withdrawalApplyMapper) {
        this.fundAccountService = fundAccountService;
        this.fundQueryMapper = fundQueryMapper;
        this.walletLogMapper = walletLogMapper;
        this.billMapper = billMapper;
        this.withdrawalApplyMapper = withdrawalApplyMapper;
    }

    public MerchantFinanceOverviewVO merchantOverview(Long merchantId) {
        MerchantAccount account = fundAccountService.ensureAccount(merchantId);
        MerchantFinanceOverviewVO vo = new MerchantFinanceOverviewVO();
        vo.setAvailableAmount(account.getAvailableAmount());
        vo.setFrozenAmount(account.getFrozenAmount());
        vo.setTotalIncome(account.getTotalIncome());
        vo.setTotalWithdrawn(account.getTotalWithdrawn());
        BigDecimal pending = fundQueryMapper.sumPendingSettlement(merchantId);
        vo.setPendingSettlementAmount(pending == null ? BigDecimal.ZERO : pending);
        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        BigDecimal monthIncome = walletLogMapper.sumIncomeSince(merchantId, monthStart);
        vo.setMonthIncome(monthIncome == null ? BigDecimal.ZERO : monthIncome);
        return vo;
    }

    public PlatformFinanceOverviewVO platformOverview() {
        PlatformFinanceOverviewVO vo = new PlatformFinanceOverviewVO();
        Long pendingBills = billMapper.selectCount(new LambdaQueryWrapper<SettlementBill>()
                .eq(SettlementBill::getStatus, "PENDING_AUDIT"));
        vo.setPendingSettlementCount(pendingBills == null ? 0L : pendingBills);
        Long pendingWithdrawals = withdrawalApplyMapper.selectCount(new LambdaQueryWrapper<WithdrawalApply>()
                .in(WithdrawalApply::getStatus, List.of("PENDING", "APPROVED")));
        vo.setPendingWithdrawalCount(pendingWithdrawals == null ? 0L : pendingWithdrawals);
        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        BigDecimal monthCommission = fundQueryMapper.sumSettledCommissionSince(monthStart);
        vo.setMonthCommissionIncome(monthCommission == null ? BigDecimal.ZERO : monthCommission);
        BigDecimal pendingCommission = fundQueryMapper.sumPendingCommission();
        vo.setPendingCommissionAmount(pendingCommission == null ? BigDecimal.ZERO : pendingCommission);
        BigDecimal paidOut = walletLogMapper.sumPaidWithdraw();
        vo.setPaidOutAmount(paidOut == null ? BigDecimal.ZERO : paidOut);
        return vo;
    }
}
