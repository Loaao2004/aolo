package com.aolo.trade.review.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 收藏商品。
 */
@Data
public class FavoriteVO {

    private Long productId;

    private String productName;

    private String mainImage;

    private BigDecimal minPrice;

    private String saleStatus;

    private LocalDateTime createTime;
}
