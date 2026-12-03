package com.aolo.trade.commission.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.trade.commission.service.CommissionService;
import com.aolo.trade.commission.vo.CommissionRecordVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商家佣金接口。
 */
@Tag(name = "商家佣金")
@RestController
@RequestMapping("/api/merchant/commissions")
public class MerchantCommissionController {

    private final CommissionService commissionService;
    private final StpLogic merchantStpLogic;

    public MerchantCommissionController(CommissionService commissionService,
                                        @Qualifier("merchantStpLogic") StpLogic merchantStpLogic) {
        this.commissionService = commissionService;
        this.merchantStpLogic = merchantStpLogic;
    }

    @Operation(summary = "商家佣金记录")
    @GetMapping
    public R<PageResult<CommissionRecordVO>> page(@RequestParam(required = false) String status,
                                                  PageQuery pageQuery) {
        return R.ok(commissionService.pageForMerchant(
                merchantStpLogic.getLoginIdAsLong(), status, pageQuery));
    }
}
