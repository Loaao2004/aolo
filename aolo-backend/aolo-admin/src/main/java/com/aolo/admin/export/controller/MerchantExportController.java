package com.aolo.admin.export.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.admin.export.MerchantExportService;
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
    private final StpLogic merchantStpLogic;

    public MerchantExportController(MerchantExportService merchantExportService,
                                    @Qualifier("merchantStpLogic") StpLogic merchantStpLogic) {
        this.merchantExportService = merchantExportService;
        this.merchantStpLogic = merchantStpLogic;
    }

    @Operation(summary = "导出商家订单 Excel")
    @GetMapping("/orders/export")
    public void exportOrders(@RequestParam(required = false) String status,
                             @RequestParam(required = false) String keyword,
                             @RequestParam(required = false) String startTime,
                             @RequestParam(required = false) String endTime,
                             HttpServletResponse response) throws IOException {
        merchantExportService.exportOrders(
                merchantStpLogic.getLoginIdAsLong(), status, keyword, startTime, endTime, response);
    }

    @Operation(summary = "导出商家商品 Excel")
    @GetMapping("/products/export")
    public void exportProducts(@RequestParam(required = false) String saleStatus,
                               @RequestParam(required = false) String auditStatus,
                               @RequestParam(required = false) String keyword,
                               HttpServletResponse response) throws IOException {
        merchantExportService.exportProducts(
                merchantStpLogic.getLoginIdAsLong(), saleStatus, auditStatus, keyword, response);
    }

    @Operation(summary = "导出商家售后 Excel")
    @GetMapping("/after-sales/export")
    public void exportAfterSales(@RequestParam(required = false) String status,
                                 @RequestParam(required = false) String keyword,
                                 HttpServletResponse response) throws IOException {
        merchantExportService.exportAfterSales(
                merchantStpLogic.getLoginIdAsLong(), status, keyword, response);
    }

    @Operation(summary = "导出商家经营日报 Excel")
    @GetMapping("/dashboard/export")
    public void exportDashboard(@RequestParam(required = false) Integer days,
                                HttpServletResponse response) throws IOException {
        merchantExportService.exportDashboard(merchantStpLogic.getLoginIdAsLong(), days, response);
    }
}
