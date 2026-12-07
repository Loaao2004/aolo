package com.aolo.trade.coupon.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.trade.coupon.dto.CouponCreateDTO;
import com.aolo.trade.coupon.service.CouponService;
import com.aolo.trade.coupon.vo.CouponCreateVO;
import com.aolo.trade.coupon.vo.CouponVO;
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
 * 平台优惠券管理接口。
 */
@Tag(name = "平台优惠券")
@RestController
@RequestMapping("/api/platform/coupons")
public class PlatformCouponController {

    private final CouponService couponService;
    private final StpLogic platformStpLogic;

    public PlatformCouponController(CouponService couponService,
                                    @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.couponService = couponService;
        this.platformStpLogic = platformStpLogic;
    }

    @Operation(summary = "创建优惠券")
    @PostMapping
    public R<CouponCreateVO> create(@Valid @RequestBody CouponCreateDTO dto) {
        String couponNo = couponService.create(platformStpLogic.getLoginIdAsLong(), dto);
        return R.ok(new CouponCreateVO(couponNo));
    }

    @Operation(summary = "修改草稿优惠券")
    @PutMapping("/{couponNo}")
    public R<Void> update(@PathVariable String couponNo, @Valid @RequestBody CouponCreateDTO dto) {
        couponService.update(couponNo, dto);
        return R.ok();
    }

    @Operation(summary = "启用优惠券")
    @PostMapping("/{couponNo}/activate")
    public R<Void> activate(@PathVariable String couponNo) {
        couponService.activate(couponNo);
        return R.ok();
    }

    @Operation(summary = "停用优惠券")
    @PostMapping("/{couponNo}/disable")
    public R<Void> disable(@PathVariable String couponNo) {
        couponService.disable(couponNo);
        return R.ok();
    }

    @Operation(summary = "平台优惠券列表")
    @GetMapping
    public R<PageResult<CouponVO>> page(@RequestParam(required = false) String status,
                                        PageQuery pageQuery) {
        return R.ok(couponService.pagePlatform(status, pageQuery));
    }

    @Operation(summary = "平台优惠券详情")
    @GetMapping("/{couponNo}")
    public R<CouponVO> detail(@PathVariable String couponNo) {
        return R.ok(couponService.detailPlatform(couponNo));
    }
}
