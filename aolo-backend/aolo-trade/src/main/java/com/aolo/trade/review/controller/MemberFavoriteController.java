package com.aolo.trade.review.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.response.R;
import com.aolo.trade.review.service.ReviewService;
import com.aolo.trade.review.vo.FavoriteStatusVO;
import com.aolo.trade.review.vo.FavoriteVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 买家商品收藏接口。
 */
@Tag(name = "买家收藏")
@RestController
@RequestMapping("/api/member/favorites")
public class MemberFavoriteController {

    private final ReviewService reviewService;
    private final StpLogic memberStpLogic;

    public MemberFavoriteController(ReviewService reviewService,
                                    @Qualifier("memberStpLogic") StpLogic memberStpLogic) {
        this.reviewService = reviewService;
        this.memberStpLogic = memberStpLogic;
    }

    @Operation(summary = "收藏/取消收藏")
    @PostMapping("/{productId}")
    public R<FavoriteStatusVO> toggle(@PathVariable Long productId) {
        return R.ok(reviewService.toggleFavorite(memberStpLogic.getLoginIdAsLong(), productId));
    }

    @Operation(summary = "我的收藏")
    @GetMapping
    public R<List<FavoriteVO>> list() {
        return R.ok(reviewService.listFavorites(memberStpLogic.getLoginIdAsLong()));
    }

    @Operation(summary = "商品收藏状态")
    @GetMapping("/{productId}/status")
    public R<FavoriteStatusVO> status(@PathVariable Long productId) {
        return R.ok(reviewService.favoriteStatus(memberStpLogic.getLoginIdAsLong(), productId));
    }
}
