package com.aolo.trade.cart.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.response.R;
import com.aolo.trade.cart.service.CartService;
import com.aolo.trade.cart.vo.CheckoutPreviewVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 买家结算接口。
 */
@Tag(name = "买家结算")
@RestController
@RequestMapping("/api/member/checkout")
public class MemberCheckoutController {

    private final CartService cartService;
    private final StpLogic memberStpLogic;

    public MemberCheckoutController(CartService cartService,
                                    @Qualifier("memberStpLogic") StpLogic memberStpLogic) {
        this.cartService = cartService;
        this.memberStpLogic = memberStpLogic;
    }

    @Operation(summary = "结算预览")
    @GetMapping("/preview")
    public R<CheckoutPreviewVO> preview(@RequestParam(required = false) List<Long> cartItemIds,
                                        @RequestParam(required = false) Long memberCouponId) {
        return R.ok(cartService.preview(memberStpLogic.getLoginIdAsLong(), cartItemIds, memberCouponId));
    }
}
