package com.aolo.trade.review.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.merchant.service.MerchantPermissionService;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.trade.review.dto.ReviewReplyDTO;
import com.aolo.trade.review.service.ReviewService;
import com.aolo.trade.review.vo.ReviewVO;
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
 * 商家评价接口。
 */
@Tag(name = "商家评价")
@RestController
@RequestMapping("/api/merchant/reviews")
public class MerchantReviewController {

    private final ReviewService reviewService;
    private final StpLogic merchantStpLogic;

    public MerchantReviewController(ReviewService reviewService,
                                    @Qualifier("merchantStpLogic") StpLogic merchantStpLogic) {
        this.reviewService = reviewService;
        this.merchantStpLogic = merchantStpLogic;
    }

    @Operation(summary = "商家评价列表")
    @GetMapping
    public R<PageResult<ReviewVO>> page(@RequestParam(required = false) String status,
                                        PageQuery pageQuery) {
        return R.ok(reviewService.pageMerchantReviews(merchantStpLogic.getLoginIdAsLong(), status, pageQuery));
    }

    @Operation(summary = "回复评价")
    @PostMapping("/{reviewId}/reply")
    public R<Void> reply(@PathVariable Long reviewId, @Valid @RequestBody ReviewReplyDTO dto) {
        merchantStpLogic.checkPermission(MerchantPermissionService.REVIEW_REPLY);
        reviewService.reply(merchantStpLogic.getLoginIdAsLong(), reviewId, dto);
        return R.ok();
    }
}
