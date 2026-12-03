package com.aolo.account.merchant.controller;

import com.aolo.account.merchant.dto.MerchantApplyDTO;
import com.aolo.account.merchant.service.MerchantApplyService;
import com.aolo.account.merchant.vo.MerchantApplyResultVO;
import com.aolo.common.response.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商家入驻申请接口。
 */
@Tag(name = "商家入驻")
@RestController
@RequestMapping("/api/public/merchant")
public class PublicMerchantApplyController {

    private final MerchantApplyService merchantApplyService;

    public PublicMerchantApplyController(MerchantApplyService merchantApplyService) {
        this.merchantApplyService = merchantApplyService;
    }

    @Operation(summary = "提交商家入驻申请")
    @PostMapping("/apply")
    public R<MerchantApplyResultVO> apply(@Valid @RequestBody MerchantApplyDTO dto) {
        return R.ok(merchantApplyService.apply(dto));
    }
}
