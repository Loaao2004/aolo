package com.aolo.trade.fund.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.merchant.service.MerchantAccessService;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.trade.fund.dto.WithdrawalApplyDTO;
import com.aolo.trade.fund.entity.MerchantWalletLog;
import com.aolo.trade.fund.service.FinanceOverviewService;
import com.aolo.trade.fund.service.FundAccountService;
import com.aolo.trade.fund.service.SettlementService;
import com.aolo.trade.fund.service.WithdrawalService;
import com.aolo.trade.fund.vo.MerchantFinanceOverviewVO;
import com.aolo.trade.fund.vo.SettlementBillVO;
import com.aolo.trade.fund.vo.SettlementDetailVO;
import com.aolo.trade.fund.vo.WithdrawalVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 商家资金中心接口：总览 / 流水 / 结算单 / 提现。
 */
@Tag(name = "商家资金")
@RestController
@RequestMapping("/api/merchant")
public class MerchantFinanceController {

    private final FinanceOverviewService financeOverviewService;
    private final FundAccountService fundAccountService;
    private final SettlementService settlementService;
    private final WithdrawalService withdrawalService;
    private final MerchantAccessService merchantAccessService;
    private final StpLogic merchantStpLogic;

    public MerchantFinanceController(FinanceOverviewService financeOverviewService,
                                     FundAccountService fundAccountService,
                                     SettlementService settlementService,
                                     WithdrawalService withdrawalService,
                                     MerchantAccessService merchantAccessService,
                                     @Qualifier("merchantStpLogic") StpLogic merchantStpLogic) {
        this.financeOverviewService = financeOverviewService;
        this.fundAccountService = fundAccountService;
        this.settlementService = settlementService;
        this.withdrawalService = withdrawalService;
        this.merchantAccessService = merchantAccessService;
        this.merchantStpLogic = merchantStpLogic;
    }

    private Long merchantId() {
        return merchantAccessService.requireActiveUser(merchantStpLogic.getLoginIdAsLong()).getMerchantId();
    }

    @Operation(summary = "商家资金总览")
    @GetMapping("/finance/overview")
    public R<MerchantFinanceOverviewVO> overview() {
        return R.ok(financeOverviewService.merchantOverview(merchantId()));
    }

    @Operation(summary = "商家资金流水")
    @GetMapping("/finance/logs")
    public R<PageResult<MerchantWalletLog>> logs(@RequestParam(required = false) String type, PageQuery pageQuery) {
        return R.ok(fundAccountService.pageLogs(merchantId(), type, pageQuery));
    }

    @Operation(summary = "商家结算单列表")
    @GetMapping("/settlements")
    public R<PageResult<SettlementBillVO>> settlements(@RequestParam(required = false) String status,
                                                       @RequestParam(required = false)
                                                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodStart,
                                                       @RequestParam(required = false)
                                                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodEnd,
                                                       PageQuery pageQuery) {
        return R.ok(settlementService.pageForMerchant(merchantStpLogic.getLoginIdAsLong(),
                status, periodStart, periodEnd, pageQuery));
    }

    @Operation(summary = "商家结算单详情")
    @GetMapping("/settlements/{id}")
    public R<SettlementDetailVO> settlementDetail(@PathVariable Long id) {
        return R.ok(settlementService.detailForMerchant(merchantStpLogic.getLoginIdAsLong(), id));
    }

    @Operation(summary = "商家提现记录")
    @GetMapping("/withdrawals")
    public R<PageResult<WithdrawalVO>> withdrawals(@RequestParam(required = false) String status,
                                                   PageQuery pageQuery) {
        return R.ok(withdrawalService.pageForMerchant(merchantStpLogic.getLoginIdAsLong(), status, pageQuery));
    }

    @Operation(summary = "商家提现详情")
    @GetMapping("/withdrawals/{id}")
    public R<WithdrawalVO> withdrawalDetail(@PathVariable Long id) {
        return R.ok(withdrawalService.detailForMerchant(merchantStpLogic.getLoginIdAsLong(), id));
    }

    @Operation(summary = "提交提现申请")
    @PostMapping("/withdrawals")
    public R<Long> applyWithdrawal(@Valid @RequestBody WithdrawalApplyDTO dto) {
        return R.ok(withdrawalService.apply(merchantStpLogic.getLoginIdAsLong(), dto));
    }
}
