package com.aolo.account.merchant.penalty.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.merchant.entity.MerchantUser;
import com.aolo.account.merchant.penalty.service.MerchantPenaltyService;
import com.aolo.account.merchant.penalty.vo.MerchantPenaltyVO;
import com.aolo.account.merchant.service.MerchantAccessService;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商家自己的处罚记录。
 */
@Tag(name = "商家违规处罚")
@RestController
@RequestMapping("/api/merchant/penalties")
public class MerchantPenaltyController {

    private final MerchantPenaltyService penaltyService;
    private final MerchantAccessService merchantAccessService;
    private final StpLogic merchantStpLogic;

    public MerchantPenaltyController(MerchantPenaltyService penaltyService,
                                     MerchantAccessService merchantAccessService,
                                     @Qualifier("merchantStpLogic") StpLogic merchantStpLogic) {
        this.penaltyService = penaltyService;
        this.merchantAccessService = merchantAccessService;
        this.merchantStpLogic = merchantStpLogic;
    }

    @Operation(summary = "我的处罚记录")
    @GetMapping
    public R<PageResult<MerchantPenaltyVO>> page(@RequestParam(required = false) String status,
                                                 PageQuery pageQuery) {
        MerchantUser user = merchantAccessService.requireActiveUser(merchantStpLogic.getLoginIdAsLong());
        return R.ok(penaltyService.page(status, user.getMerchantId(), null, pageQuery));
    }
}
