package com.aolo.admin.dashboard.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.admin.dashboard.service.DashboardService;
import com.aolo.admin.dashboard.vo.CategoryShareVO;
import com.aolo.admin.dashboard.vo.PlatformDashboardVO;
import com.aolo.admin.export.PlatformExportService;
import com.aolo.common.metrics.BusinessMetrics;
import com.aolo.common.response.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * 平台数据看板接口。
 */
@Tag(name = "平台数据看板")
@RestController
@RequestMapping("/api/platform/dashboard")
public class PlatformDashboardController {

    private final DashboardService dashboardService;
    private final PlatformExportService platformExportService;
    private final StpLogic platformStpLogic;
    private final BusinessMetrics metrics;

    public PlatformDashboardController(DashboardService dashboardService,
                                       PlatformExportService platformExportService,
                                       @Qualifier("platformStpLogic") StpLogic platformStpLogic,
                                       BusinessMetrics metrics) {
        this.dashboardService = dashboardService;
        this.platformExportService = platformExportService;
        this.platformStpLogic = platformStpLogic;
        this.metrics = metrics;
    }

    @Operation(summary = "平台看板概览")
    @GetMapping("/overview")
    public R<PlatformDashboardVO> overview() {
        platformStpLogic.checkPermission("platform:dashboard:view");
        return R.ok(dashboardService.platformOverview());
    }

    @Operation(summary = "平台看板一级类目销售占比")
    @GetMapping("/category-share")
    public R<CategoryShareVO> categoryShare(@RequestParam(required = false) String range) {
        platformStpLogic.checkPermission("platform:dashboard:view");
        return R.ok(dashboardService.platformCategoryShare(range));
    }

    @Operation(summary = "导出平台看板 Excel（KPI / 趋势 / 类目占比）")
    @GetMapping("/export.xlsx")
    @com.aolo.common.ratelimit.RateLimit(name = "export", limit = 10, windowSeconds = 60)
    public void export(@RequestParam(required = false) String range,
                       @RequestParam(required = false) String sections,
                       HttpServletResponse response) throws IOException {
        platformStpLogic.checkPermission("platform:dashboard:export");
        metrics.export("platform.dashboard");
        platformExportService.exportDashboard(range, sections, response);
    }
}
