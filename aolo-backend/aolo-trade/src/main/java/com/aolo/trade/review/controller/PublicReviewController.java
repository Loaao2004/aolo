package com.aolo.trade.review.controller;

import com.aolo.common.request.PageQuery;
import com.aolo.common.response.R;
import com.aolo.trade.review.service.ReviewService;
import com.aolo.trade.review.vo.ProductReviewPageVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 公开商品评价接口。
 */
@Tag(name = "公开商品评价")
@RestController
@RequestMapping("/api/public/products")
public class PublicReviewController {

    private final ReviewService reviewService;

    public PublicReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @Operation(summary = "商品评价列表")
    @GetMapping("/{productId}/reviews")
    public R<ProductReviewPageVO> reviews(@PathVariable Long productId, PageQuery pageQuery) {
        return R.ok(reviewService.pageProductReviews(productId, pageQuery));
    }
}
