package com.aolo.trade.aftersale.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.merchant.service.MerchantPermissionService;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.trade.aftersale.dto.AfterSaleAuditDTO;
import com.aolo.trade.aftersale.service.AfterSaleService;
import com.aolo.trade.aftersale.service.AfterSaleSlaConfigService;
import com.aolo.trade.aftersale.vo.AfterSaleDetailVO;
import com.aolo.trade.aftersale.vo.AfterSaleListVO;
import com.aolo.trade.aftersale.vo.AfterSaleSlaConfigVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商家售后接口。
 */
@Tag(name = "商家售后")
@RestController
@RequestMapping("/api/merchant/after-sales")
public class MerchantAfterSaleController {

    private final AfterSaleService afterSaleService;
    private final AfterSaleSlaConfigService afterSaleSlaConfigService;
    private final StpLogic merchantStpLogic;

    public MerchantAfterSaleController(AfterSaleService afterSaleService,
                                       AfterSaleSlaConfigService afterSaleSlaConfigService,
                                       @Qualifier("merchantStpLogic") StpLogic merchantStpLogic) {
        this.afterSaleService = afterSaleService;
        this.afterSaleSlaConfigService = afterSaleSlaConfigService;
        this.merchantStpLogic = merchantStpLogic;
    }

    @Operation(summary = "商家售后列表")
    @GetMapping
    public R<PageResult<AfterSaleListVO>> page(@RequestParam(required = false) String status,
                                               @RequestParam(required = false) String keyword,
                                               PageQuery pageQuery) {
        return R.ok(afterSaleService.pageForMerchant(merchantStpLogic.getLoginIdAsLong(),
                status, keyword, pageQuery));
    }

    @Operation(summary = "商家售后详情")
    @GetMapping("/{afterSaleNo}")
    public R<AfterSaleDetailVO> detail(@PathVariable String afterSaleNo) {
        return R.ok(afterSaleService.detailForMerchant(merchantStpLogic.getLoginIdAsLong(), afterSaleNo));
    }

    @Operation(summary = "查询售后 SLA 阈值")
    @GetMapping("/sla-config")
    public R<AfterSaleSlaConfigVO> getSlaConfig() {
        return R.ok(afterSaleSlaConfigService.getConfig());
    }

    @Operation(summary = "商家同意售后")
    @PostMapping("/{afterSaleNo}/approve")
    public R<Void> approve(@PathVariable String afterSaleNo,
                           @Valid @RequestBody(required = false) AfterSaleAuditDTO dto) {
        merchantStpLogic.checkPermission(MerchantPermissionService.AFTER_SALE_HANDLE);
        afterSaleService.approve(merchantStpLogic.getLoginIdAsLong(), afterSaleNo, dto);
        return R.ok();
    }

    @Operation(summary = "商家拒绝售后")
    @PostMapping("/{afterSaleNo}/reject")
    public R<Void> reject(@PathVariable String afterSaleNo,
                          @Valid @RequestBody AfterSaleAuditDTO dto) {
        merchantStpLogic.checkPermission(MerchantPermissionService.AFTER_SALE_HANDLE);
        afterSaleService.reject(merchantStpLogic.getLoginIdAsLong(), afterSaleNo, dto);
        return R.ok();
    }

    @Operation(summary = "商家确认收到退货")
    @PostMapping("/{afterSaleNo}/confirm-receipt")
    public R<Void> confirmReceipt(@PathVariable String afterSaleNo,
                                  @Valid @RequestBody(required = false) AfterSaleAuditDTO dto) {
        merchantStpLogic.checkPermission(MerchantPermissionService.AFTER_SALE_HANDLE);
        afterSaleService.confirmReceipt(merchantStpLogic.getLoginIdAsLong(), afterSaleNo, dto);
        return R.ok();
    }
}
