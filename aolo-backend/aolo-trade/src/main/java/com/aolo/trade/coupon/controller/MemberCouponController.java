package com.aolo.trade.coupon.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.response.R;
import com.aolo.trade.coupon.service.CouponService;
import com.aolo.trade.coupon.vo.CouponAvailableVO;
import com.aolo.trade.coupon.vo.MemberCouponClaimVO;
import com.aolo.trade.coupon.vo.MemberCouponVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 买家优惠券接口。
 */
@Tag(name = "买家优惠券")
@RestController
@RequestMapping("/api/member/coupons")
public class MemberCouponController {

    private final CouponService couponService;
    private final StpLogic memberStpLogic;

    public MemberCouponController(CouponService couponService,
                                  @Qualifier("memberStpLogic") StpLogic memberStpLogic) {
        this.couponService = couponService;
        this.memberStpLogic = memberStpLogic;
    }

    @Operation(summary = "可领取优惠券")
    @GetMapping("/available")
    public R<List<CouponAvailableVO>> available() {
        return R.ok(couponService.available(memberStpLogic.getLoginIdAsLong()));
    }

    @Operation(summary = "领取优惠券")
    @PostMapping("/{couponNo}/claim")
    public R<MemberCouponClaimVO> claim(@PathVariable String couponNo) {
        String memberCouponNo = couponService.claim(memberStpLogic.getLoginIdAsLong(), couponNo);
        return R.ok(new MemberCouponClaimVO(memberCouponNo));
    }

    @Operation(summary = "我的优惠券")
    @GetMapping
    public R<List<MemberCouponVO>> myCoupons(@RequestParam(required = false) String status) {
        return R.ok(couponService.myCoupons(memberStpLogic.getLoginIdAsLong(), status));
    }

    @Operation(summary = "指定金额可用优惠券")
    @GetMapping("/usable")
    public R<List<MemberCouponVO>> usable(@RequestParam BigDecimal amount,
                                          @RequestParam(required = false) String storeAmounts) {
        return R.ok(couponService.usableCoupons(memberStpLogic.getLoginIdAsLong(), amount,
                parseStoreAmounts(storeAmounts)));
    }

    /**
     * storeAmounts 格式：storeId:金额,storeId:金额，用于店铺券按店铺小计判断可用性。
     */
    private Map<Long, BigDecimal> parseStoreAmounts(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        for (String part : raw.split(",")) {
            String[] pair = part.split(":");
            if (pair.length != 2) {
                continue;
            }
            try {
                result.put(Long.parseLong(pair[0].trim()), new BigDecimal(pair[1].trim()));
            } catch (NumberFormatException ignored) {
                // 忽略非法片段
            }
        }
        return result;
    }
}
