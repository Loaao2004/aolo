package com.aolo.admin.dashboard.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.admin.dashboard.service.DashboardService;
import com.aolo.admin.dashboard.vo.PlatformDashboardVO;
import com.aolo.common.response.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台数据看板接口。
 */
@Tag(name = "平台数据看板")
@RestController
@RequestMapping("/api/platform/dashboard")
public class PlatformDashboardController {

    private final DashboardService dashboardService;
    private final StpLogic platformStpLogic;

    public PlatformDashboardController(DashboardService dashboardService,
                                       @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.dashboardService = dashboardService;
        this.platformStpLogic = platformStpLogic;
    }

    @Operation(summary = "平台看板概览")
    @GetMapping("/overview")
    public R<PlatformDashboardVO> overview() {
        platformStpLogic.checkPermission("platform:dashboard:view");
        return R.ok(dashboardService.platformOverview());
    }
}
