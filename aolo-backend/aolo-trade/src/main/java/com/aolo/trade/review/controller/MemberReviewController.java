package com.aolo.trade.review.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.trade.review.dto.ReviewCreateDTO;
import com.aolo.trade.review.service.ReviewService;
import com.aolo.trade.review.vo.PendingReviewVO;
import com.aolo.trade.review.vo.ReviewCreateVO;
import com.aolo.trade.review.vo.ReviewVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 买家评价接口。
 */
@Tag(name = "买家评价")
@RestController
@RequestMapping("/api/member/reviews")
public class MemberReviewController {

    private final ReviewService reviewService;
    private final StpLogic memberStpLogic;

    public MemberReviewController(ReviewService reviewService,
                                  @Qualifier("memberStpLogic") StpLogic memberStpLogic) {
        this.reviewService = reviewService;
        this.memberStpLogic = memberStpLogic;
    }

    @Operation(summary = "提交评价")
    @PostMapping
    public R<ReviewCreateVO> create(@Valid @RequestBody ReviewCreateDTO dto) {
        Long reviewId = reviewService.createReview(memberStpLogic.getLoginIdAsLong(), dto);
        return R.ok(new ReviewCreateVO(reviewId));
    }

    @Operation(summary = "我的评价")
    @GetMapping
    public R<PageResult<ReviewVO>> page(PageQuery pageQuery) {
        return R.ok(reviewService.pageMyReviews(memberStpLogic.getLoginIdAsLong(), pageQuery));
    }

    @Operation(summary = "待评价订单项")
    @GetMapping("/pending")
    public R<List<PendingReviewVO>> pending() {
        return R.ok(reviewService.pendingReviews(memberStpLogic.getLoginIdAsLong()));
    }
}
