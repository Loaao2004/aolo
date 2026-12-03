package com.aolo.trade.commission.controller;

import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.trade.commission.dto.CommissionRuleUpdateDTO;
import com.aolo.trade.commission.service.CommissionService;
import com.aolo.trade.commission.vo.CommissionRecordVO;
import com.aolo.trade.commission.vo.CommissionRuleVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台佣金接口。
 */
@Tag(name = "平台佣金")
@RestController
@RequestMapping("/api/platform")
public class PlatformCommissionController {

    private final CommissionService commissionService;

    public PlatformCommissionController(CommissionService commissionService) {
        this.commissionService = commissionService;
    }

    @Operation(summary = "查询佣金规则")
    @GetMapping("/commission-rule")
    public R<CommissionRuleVO> getRule() {
        return R.ok(commissionService.getRule());
    }

    @Operation(summary = "修改佣金规则")
    @PutMapping("/commission-rule")
    public R<CommissionRuleVO> updateRule(@Valid @RequestBody CommissionRuleUpdateDTO dto) {
        return R.ok(commissionService.updateRule(dto.getRate()));
    }

    @Operation(summary = "佣金记录列表")
    @GetMapping("/commission-records")
    public R<PageResult<CommissionRecordVO>> records(@RequestParam(required = false) String status,
                                                     @RequestParam(required = false) Long merchantId,
                                                     PageQuery pageQuery) {
        return R.ok(commissionService.pageForPlatform(status, merchantId, pageQuery));
    }

    @Operation(summary = "结算佣金记录")
    @PostMapping("/commission-records/{id}/settle")
    public R<Void> settle(@PathVariable Long id) {
        commissionService.settle(id);
        return R.ok();
    }
}
