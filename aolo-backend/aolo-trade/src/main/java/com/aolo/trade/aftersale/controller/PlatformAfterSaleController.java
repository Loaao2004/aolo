package com.aolo.trade.aftersale.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.trade.aftersale.dto.AfterSaleArbitrateDTO;
import com.aolo.trade.aftersale.dto.AfterSaleSlaConfigUpdateDTO;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台售后仲裁接口。
 */
@Tag(name = "平台售后仲裁")
@RestController
@RequestMapping("/api/platform/after-sales")
public class PlatformAfterSaleController {

    private final AfterSaleService afterSaleService;
    private final AfterSaleSlaConfigService afterSaleSlaConfigService;
    private final StpLogic platformStpLogic;

    public PlatformAfterSaleController(AfterSaleService afterSaleService,
                                       AfterSaleSlaConfigService afterSaleSlaConfigService,
                                       @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.afterSaleService = afterSaleService;
        this.afterSaleSlaConfigService = afterSaleSlaConfigService;
        this.platformStpLogic = platformStpLogic;
    }

    @Operation(summary = "平台售后列表")
    @GetMapping
    public R<PageResult<AfterSaleListVO>> page(@RequestParam(required = false) String status,
                                               @RequestParam(required = false) String keyword,
                                               PageQuery pageQuery) {
        return R.ok(afterSaleService.pageForPlatform(status, keyword, pageQuery));
    }

    @Operation(summary = "平台售后详情")
    @GetMapping("/{afterSaleNo}")
    public R<AfterSaleDetailVO> detail(@PathVariable String afterSaleNo) {
        return R.ok(afterSaleService.detailForPlatform(afterSaleNo));
    }

    @Operation(summary = "平台仲裁")
    @PostMapping("/{afterSaleNo}/arbitrate")
    public R<Void> arbitrate(@PathVariable String afterSaleNo,
                             @Valid @RequestBody AfterSaleArbitrateDTO dto) {
        afterSaleService.arbitrate(platformStpLogic.getLoginIdAsLong(), afterSaleNo, dto);
        return R.ok();
    }

    @Operation(summary = "退款失败重试")
    @PostMapping("/{afterSaleNo}/retry-refund")
    public R<Void> retryRefund(@PathVariable String afterSaleNo) {
        afterSaleService.retryRefund(platformStpLogic.getLoginIdAsLong(), afterSaleNo);
        return R.ok();
    }

    @Operation(summary = "查询售后 SLA 阈值")
    @GetMapping("/sla-config")
    public R<AfterSaleSlaConfigVO> getSlaConfig() {
        return R.ok(afterSaleSlaConfigService.getConfig());
    }

    @Operation(summary = "修改售后 SLA 阈值")
    @PutMapping("/sla-config")
    public R<AfterSaleSlaConfigVO> updateSlaConfig(@Valid @RequestBody AfterSaleSlaConfigUpdateDTO dto) {
        return R.ok(afterSaleSlaConfigService.update(platformStpLogic.getLoginIdAsLong(), dto));
    }
}
