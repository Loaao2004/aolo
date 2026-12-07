package com.aolo.trade.review.vo;

import com.aolo.common.response.PageResult;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 商品评价分页与评分统计。
 */
@Data
public class ProductReviewPageVO {

    private BigDecimal averageRating;

    private Long reviewCount;

    private PageResult<ReviewVO> reviews;
}
