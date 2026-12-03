package com.aolo.account.merchant.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.merchant.dto.MerchantAuditDTO;
import com.aolo.account.merchant.service.MerchantApplyService;
import com.aolo.account.merchant.vo.MerchantApplyVO;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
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
 * 平台商家审核接口。
 */
@Tag(name = "平台商家审核")
@RestController
@RequestMapping("/api/platform/merchants")
public class PlatformMerchantController {

    private final MerchantApplyService merchantApplyService;
    private final StpLogic platformStpLogic;

    public PlatformMerchantController(MerchantApplyService merchantApplyService,
                                      @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.merchantApplyService = merchantApplyService;
        this.platformStpLogic = platformStpLogic;
    }

    @Operation(summary = "商家入驻申请列表")
    @GetMapping
    public R<PageResult<MerchantApplyVO>> page(@RequestParam(required = false) String status,
                                               @RequestParam(required = false) String keyword,
                                               PageQuery pageQuery) {
        return R.ok(merchantApplyService.page(status, keyword, pageQuery));
    }

    @Operation(summary = "商家入驻申请详情")
    @GetMapping("/{id}")
    public R<MerchantApplyVO> detail(@PathVariable Long id) {
        return R.ok(merchantApplyService.detail(id));
    }

    @Operation(summary = "审核通过")
    @PostMapping("/{id}/approve")
    public R<Void> approve(@PathVariable Long id,
                           @Valid @RequestBody(required = false) MerchantAuditDTO dto) {
        Long reviewerId = platformStpLogic.getLoginIdAsLong();
        merchantApplyService.approve(id, reviewerId, dto == null ? null : dto.getRemark());
        return R.ok();
    }

    @Operation(summary = "审核驳回")
    @PostMapping("/{id}/reject")
    public R<Void> reject(@PathVariable Long id,
                          @Valid @RequestBody(required = false) MerchantAuditDTO dto) {
        Long reviewerId = platformStpLogic.getLoginIdAsLong();
        merchantApplyService.reject(id, reviewerId, dto == null ? null : dto.getRemark());
        return R.ok();
    }
}
