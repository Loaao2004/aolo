package com.aolo.admin.dashboard.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.admin.dashboard.service.DashboardService;
import com.aolo.admin.dashboard.vo.DistributionVO;
import com.aolo.admin.dashboard.vo.MerchantDashboardVO;
import com.aolo.common.response.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商家数据看板接口。
 */
@Tag(name = "商家数据看板")
@RestController
@RequestMapping("/api/merchant/dashboard")
public class MerchantDashboardController {

    private final DashboardService dashboardService;
    private final StpLogic merchantStpLogic;

    public MerchantDashboardController(DashboardService dashboardService,
                                       @Qualifier("merchantStpLogic") StpLogic merchantStpLogic) {
        this.dashboardService = dashboardService;
        this.merchantStpLogic = merchantStpLogic;
    }

    @Operation(summary = "商家看板概览")
    @GetMapping("/overview")
    public R<MerchantDashboardVO> overview() {
        return R.ok(dashboardService.merchantOverview(merchantStpLogic.getLoginIdAsLong()));
    }

    @Operation(summary = "商家看板构成（一级分类销售占比 / 订单状态分布）")
    @GetMapping("/distribution")
    public R<DistributionVO> distribution(@RequestParam(required = false) Integer days,
                                          @RequestParam(required = false) String dimension) {
        return R.ok(dashboardService.merchantDistribution(
                merchantStpLogic.getLoginIdAsLong(), days, dimension));
    }
}
