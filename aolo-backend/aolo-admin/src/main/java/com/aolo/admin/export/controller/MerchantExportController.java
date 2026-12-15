package com.aolo.admin.export.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.admin.export.MerchantExportService;
import com.aolo.admin.export.SettlementExportService;
import com.aolo.common.metrics.BusinessMetrics;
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
 * 商家端 Excel 导出接口（服务端生成 xlsx）。
 */
@Tag(name = "商家导出")
@RestController
@RequestMapping("/api/merchant")
public class MerchantExportController {

    private final MerchantExportService merchantExportService;
    private final SettlementExportService settlementExportService;
    private final StpLogic merchantStpLogic;
    private final BusinessMetrics metrics;

    public MerchantExportController(MerchantExportService merchantExportService,
                                    SettlementExportService settlementExportService,
                                    @Qualifier("merchantStpLogic") StpLogic merchantStpLogic,
                                    BusinessMetrics metrics) {
        this.merchantExportService = merchantExportService;
        this.settlementExportService = settlementExportService;
        this.merchantStpLogic = merchantStpLogic;
        this.metrics = metrics;
    }

    @Operation(summary = "导出商家订单 Excel")
    @GetMapping("/orders/export")
    @com.aolo.common.ratelimit.RateLimit(name = "export", limit = 10, windowSeconds = 60)
    public void exportOrders(@RequestParam(required = false) String status,
                             @RequestParam(required = false) String keyword,
                             @RequestParam(required = false) String startTime,
                             @RequestParam(required = false) String endTime,
                             HttpServletResponse response) throws IOException {
        metrics.export("merchant.orders");
        merchantExportService.exportOrders(
                merchantStpLogic.getLoginIdAsLong(), status, keyword, startTime, endTime, response);
    }

    @Operation(summary = "导出商家商品 Excel")
    @GetMapping("/products/export")
    @com.aolo.common.ratelimit.RateLimit(name = "export", limit = 10, windowSeconds = 60)
    public void exportProducts(@RequestParam(required = false) String saleStatus,
                               @RequestParam(required = false) String auditStatus,
                               @RequestParam(required = false) String keyword,
                               HttpServletResponse response) throws IOException {
        metrics.export("merchant.products");
        merchantExportService.exportProducts(
                merchantStpLogic.getLoginIdAsLong(), saleStatus, auditStatus, keyword, response);
    }

    @Operation(summary = "导出商家售后 Excel")
    @GetMapping("/after-sales/export")
    @com.aolo.common.ratelimit.RateLimit(name = "export", limit = 10, windowSeconds = 60)
    public void exportAfterSales(@RequestParam(required = false) String status,
                                 @RequestParam(required = false) String keyword,
                                 HttpServletResponse response) throws IOException {
        metrics.export("merchant.after-sales");
        merchantExportService.exportAfterSales(
                merchantStpLogic.getLoginIdAsLong(), status, keyword, response);
    }

    @Operation(summary = "导出商家经营日报 Excel")
    @GetMapping("/dashboard/export")
    @com.aolo.common.ratelimit.RateLimit(name = "export", limit = 10, windowSeconds = 60)
    public void exportDashboard(@RequestParam(required = false) Integer days,
                                HttpServletResponse response) throws IOException {
        metrics.export("merchant.dashboard");
        merchantExportService.exportDashboard(merchantStpLogic.getLoginIdAsLong(), days, response);
    }

    @Operation(summary = "导出商家对账单 Excel")
    @GetMapping("/settlements/export")
    @com.aolo.common.ratelimit.RateLimit(name = "export", limit = 10, windowSeconds = 60)
    public void exportSettlements(@RequestParam(required = false)
                                  @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
                                  java.time.LocalDate periodStart,
                                  @RequestParam(required = false)
                                  @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
                                  java.time.LocalDate periodEnd,
                                  HttpServletResponse response) throws IOException {
        metrics.export("merchant.settlements");
        settlementExportService.exportStatement(merchantStpLogic.getLoginIdAsLong(), periodStart, periodEnd, response);
    }
}
