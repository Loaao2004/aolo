package com.aolo.account.merchant.controller;

import com.aolo.account.merchant.dto.MerchantStatusDTO;
import com.aolo.account.merchant.service.MerchantService;
import com.aolo.account.merchant.vo.MerchantAccountVO;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台商家账号管理接口。
 */
@Tag(name = "平台商家管理")
@RestController
@RequestMapping("/api/platform/merchant-accounts")
public class PlatformMerchantAccountController {

    private final MerchantService merchantService;

    public PlatformMerchantAccountController(MerchantService merchantService) {
        this.merchantService = merchantService;
    }

    @Operation(summary = "商家账号列表")
    @GetMapping
    public R<PageResult<MerchantAccountVO>> page(@RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String keyword,
                                                 PageQuery pageQuery) {
        return R.ok(merchantService.page(status, keyword, pageQuery));
    }

    @Operation(summary = "启用/禁用商家")
    @PutMapping("/{id}/status")
    public R<Void> updateStatus(@PathVariable Long id,
                                @Valid @RequestBody MerchantStatusDTO dto) {
        merchantService.updateStatus(id, dto.getStatus());
        return R.ok();
    }
}
