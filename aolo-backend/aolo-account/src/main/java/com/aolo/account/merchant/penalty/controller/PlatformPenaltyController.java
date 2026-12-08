package com.aolo.account.merchant.penalty.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.merchant.penalty.dto.PenaltyCreateDTO;
import com.aolo.account.merchant.penalty.dto.PenaltyRevokeDTO;
import com.aolo.account.merchant.penalty.service.MerchantPenaltyService;
import com.aolo.account.merchant.penalty.vo.MerchantPenaltyVO;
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
 * 平台商家违规处罚接口。
 */
@Tag(name = "平台违规处罚")
@RestController
@RequestMapping("/api/platform")
public class PlatformPenaltyController {

    private final MerchantPenaltyService penaltyService;
    private final StpLogic platformStpLogic;

    public PlatformPenaltyController(MerchantPenaltyService penaltyService,
                                     @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.penaltyService = penaltyService;
        this.platformStpLogic = platformStpLogic;
    }

    @Operation(summary = "处罚列表")
    @GetMapping("/penalties")
    public R<PageResult<MerchantPenaltyVO>> page(@RequestParam(required = false) String status,
                                                 @RequestParam(required = false) Long merchantId,
                                                 @RequestParam(required = false) String keyword,
                                                 PageQuery pageQuery) {
        platformStpLogic.checkPermission("platform:penalty:manage");
        return R.ok(penaltyService.page(status, merchantId, keyword, pageQuery));
    }

    @Operation(summary = "新增商家处罚")
    @PostMapping("/merchants/{merchantId}/penalties")
    public R<Long> create(@PathVariable Long merchantId, @Valid @RequestBody PenaltyCreateDTO dto) {
        platformStpLogic.checkPermission("platform:penalty:manage");
        return R.ok(penaltyService.create(merchantId, dto, platformStpLogic.getLoginIdAsLong()));
    }

    @Operation(summary = "撤销处罚")
    @PostMapping("/penalties/{id}/revoke")
    public R<Void> revoke(@PathVariable Long id, @Valid @RequestBody PenaltyRevokeDTO dto) {
        platformStpLogic.checkPermission("platform:penalty:manage");
        penaltyService.revoke(id, dto.getReason(), platformStpLogic.getLoginIdAsLong());
        return R.ok();
    }
}
