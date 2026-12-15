package com.aolo.trade.fund.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.trade.fund.dto.SettlementAuditDTO;
import com.aolo.trade.fund.dto.SettlementGenerateDTO;
import com.aolo.trade.fund.dto.SettlementPayDTO;
import com.aolo.trade.fund.dto.WithdrawalAuditDTO;
import com.aolo.trade.fund.dto.WithdrawalPayDTO;
import com.aolo.trade.fund.service.FinanceOverviewService;
import com.aolo.trade.fund.service.SettlementService;
import com.aolo.trade.fund.service.WithdrawalService;
import com.aolo.trade.fund.vo.PlatformFinanceOverviewVO;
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
 * 平台资金接口：结算单管理与提现审核。
 */
@Tag(name = "平台资金")
@RestController
@RequestMapping("/api/platform")
public class PlatformFinanceController {

    private final FinanceOverviewService financeOverviewService;
    private final SettlementService settlementService;
    private final WithdrawalService withdrawalService;
    private final StpLogic platformStpLogic;

    public PlatformFinanceController(FinanceOverviewService financeOverviewService,
                                     SettlementService settlementService,
                                     WithdrawalService withdrawalService,
                                     @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.financeOverviewService = financeOverviewService;
        this.settlementService = settlementService;
        this.withdrawalService = withdrawalService;
        this.platformStpLogic = platformStpLogic;
    }

    @Operation(summary = "平台资金总览")
    @GetMapping("/finance/overview")
    public R<PlatformFinanceOverviewVO> overview() {
        return R.ok(financeOverviewService.platformOverview());
    }

    @Operation(summary = "按账期生成结算单")
    @PostMapping("/settlements/generate")
    public R<Integer> generate(@Valid @RequestBody SettlementGenerateDTO dto) {
        return R.ok(settlementService.generate(dto.getPeriodStart(), dto.getPeriodEnd()));
    }

    @Operation(summary = "平台结算单列表")
    @GetMapping("/settlements")
    public R<PageResult<SettlementBillVO>> settlements(@RequestParam(required = false) String status,
                                                       @RequestParam(required = false) Long merchantId,
                                                       @RequestParam(required = false) String keyword,
                                                       @RequestParam(required = false)
                                                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodStart,
                                                       @RequestParam(required = false)
                                                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodEnd,
                                                       PageQuery pageQuery) {
        return R.ok(settlementService.pageForPlatform(status, merchantId, keyword, periodStart, periodEnd, pageQuery));
    }

    @Operation(summary = "平台结算单详情")
    @GetMapping("/settlements/{id}")
    public R<SettlementDetailVO> settlementDetail(@PathVariable Long id) {
        return R.ok(settlementService.detailForPlatform(id));
    }

    @Operation(summary = "平台审核结算单")
    @PostMapping("/settlements/{id}/audit")
    public R<Void> auditSettlement(@PathVariable Long id, @Valid @RequestBody SettlementAuditDTO dto) {
        settlementService.audit(platformStpLogic.getLoginIdAsLong(), id, dto);
        return R.ok();
    }

    @Operation(summary = "平台确认结算单打款")
    @PostMapping("/settlements/{id}/pay")
    public R<Void> paySettlement(@PathVariable Long id, @Valid @RequestBody SettlementPayDTO dto) {
        settlementService.pay(platformStpLogic.getLoginIdAsLong(), id, dto);
        return R.ok();
    }

    @Operation(summary = "平台提现申请列表")
    @GetMapping("/withdrawals")
    public R<PageResult<WithdrawalVO>> withdrawals(@RequestParam(required = false) String status,
                                                   @RequestParam(required = false) String keyword,
                                                   PageQuery pageQuery) {
        return R.ok(withdrawalService.pageForPlatform(status, keyword, pageQuery));
    }

    @Operation(summary = "平台提现申请详情")
    @GetMapping("/withdrawals/{id}")
    public R<WithdrawalVO> withdrawalDetail(@PathVariable Long id) {
        return R.ok(withdrawalService.detailForPlatform(id));
    }

    @Operation(summary = "平台审核提现申请")
    @PostMapping("/withdrawals/{id}/audit")
    public R<Void> auditWithdrawal(@PathVariable Long id, @Valid @RequestBody WithdrawalAuditDTO dto) {
        withdrawalService.audit(platformStpLogic.getLoginIdAsLong(), id, dto);
        return R.ok();
    }

    @Operation(summary = "平台确认提现打款")
    @PostMapping("/withdrawals/{id}/pay")
    public R<Void> payWithdrawal(@PathVariable Long id, @Valid @RequestBody WithdrawalPayDTO dto) {
        withdrawalService.pay(platformStpLogic.getLoginIdAsLong(), id, dto);
        return R.ok();
    }
}
